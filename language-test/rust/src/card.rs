//! Everything that talks to the graphics card. It gets the same programs, textures, corners and kinds of memory as from the client.

use std::error::Error;
use std::path::Path;
use std::{fs, ptr, slice};

use ash::{Device, Entry, Instance, khr, vk};

use crate::draws::{Batch, COMMAND};
use crate::files::{Land, PLACES, SECTIONS, SEE_THROUGH, SIDES, Texture, Textures, View};
use crate::window::Window;

type Outcome<T> = Result<T, Box<dyn Error>>;

/// Memory that only the card can reach, and memory of the computer that the card can read. These are the client's kinds.
const CARD: vk::MemoryPropertyFlags = vk::MemoryPropertyFlags::DEVICE_LOCAL;
const SHARED: vk::MemoryPropertyFlags =
	vk::MemoryPropertyFlags::from_raw(vk::MemoryPropertyFlags::HOST_VISIBLE.as_raw() | vk::MemoryPropertyFlags::HOST_COHERENT.as_raw());
const PIECE: usize = 64 << 20;
/// The camera with a number, and fog and textures.
const VALUES: usize = 68;
/// Start of the frame, when the screen gave back a picture, and the end.
const MARKS: u32 = 3;
const STRIDE: u32 = (COMMAND * 4) as u32;
const COLOR: vk::ImageSubresourceRange =
	vk::ImageSubresourceRange { aspect_mask: vk::ImageAspectFlags::COLOR, base_mip_level: 0, level_count: 1, base_array_layer: 0, layer_count: 1 };

struct Buffer {
	handle: vk::Buffer,
	memory: vk::DeviceMemory,
	/// Where it is in the memory of this program, or null.
	address: *mut u8,
}

struct Image {
	handle: vk::Image,
	view: vk::ImageView,
}

/// What a frame needs for itself, because the card still draws the last one.
struct Frame {
	pool: vk::CommandPool,
	commands: vk::CommandBuffer,
	/// The card is done with this frame.
	done: vk::Fence,
	/// The screen has given back the picture that this frame draws into.
	free: vk::Semaphore,
	values: Buffer,
	list: Buffer,
	set: vk::DescriptorSet,
	started: bool,
}

struct AreaBuffers {
	corner: [f64; 3],
	/// One for each layer.
	corners: Vec<vk::Buffer>,
	order: vk::Buffer,
}

pub struct Card {
	pub name: String,
	pub present_mode: vk::PresentModeKHR,
	pub width: u32,
	pub height: u32,
	_entry: Entry,
	_instance: Instance,
	gpu: vk::PhysicalDevice,
	memory: vk::PhysicalDeviceMemoryProperties,
	pub nanos_per_step: f64,
	align: usize,
	device: Device,
	drawing: khr::dynamic_rendering::Device,
	queue: vk::Queue,
	surfaces: khr::surface::Instance,
	surface: vk::SurfaceKHR,
	swapchains: khr::swapchain::Device,
	swapchain: vk::SwapchainKHR,
	color_format: vk::Format,
	pictures: Vec<Image>,
	/// For each picture: the card has finished drawing it.
	drawn: Vec<vk::Semaphore>,
	depth: Image,
	depth_format: vk::Format,
	layout: vk::PipelineLayout,
	pipelines: Vec<vk::Pipeline>,
	see_through: Vec<bool>,
	frames: Vec<Frame>,
	clock: vk::QueryPool,
	areas: Vec<AreaBuffers>,
	/// The corners of a face in the order 0 1 2, 0 2 3, for many faces.
	order: Buffer,
	pub clear: [f32; 4],
}

impl Card {
	pub fn new(window: &Window, land: &Land, textures: &Textures, folder: &Path, width: u32, height: u32, check: bool) -> Outcome<Card> {
		unsafe {
			let entry = Entry::load()?;
			let app = vk::ApplicationInfo::default().api_version(vk::API_VERSION_1_2);
			let extensions: Vec<_> = window.extensions().iter().map(|name| name.as_ptr()).collect();
			let checker = [c"VK_LAYER_KHRONOS_validation".as_ptr()];
			let layers = if check { &checker[..] } else { &[] };
			let instance = entry.create_instance(
				&vk::InstanceCreateInfo::default().application_info(&app).enabled_extension_names(&extensions).enabled_layer_names(layers),
				None,
			)?;
			let surfaces = khr::surface::Instance::new(&entry, &instance);
			let surface = window.surface(instance.handle())?;

			let gpus = instance.enumerate_physical_devices()?;
			let discrete = |&gpu: &vk::PhysicalDevice| instance.get_physical_device_properties(gpu).device_type == vk::PhysicalDeviceType::DISCRETE_GPU;
			let gpu = gpus.iter().copied().find(discrete).or(gpus.first().copied()).ok_or("no graphics card")?;
			let about = instance.get_physical_device_properties(gpu);
			let name = about.device_name_as_c_str()?.to_string_lossy().into_owned();
			let families = instance.get_physical_device_queue_family_properties(gpu);
			let family = (0..families.len() as u32)
				.find(|&i| {
					families[i as usize].queue_flags.contains(vk::QueueFlags::GRAPHICS)
						&& surfaces.get_physical_device_surface_support(gpu, i, surface).unwrap_or(false)
				})
				.ok_or("this card can't draw into a window")?;
			let priorities = [1.0];
			let queues = [vk::DeviceQueueCreateInfo::default().queue_family_index(family).queue_priorities(&priorities)];
			let wanted = [khr::swapchain::NAME.as_ptr(), khr::dynamic_rendering::NAME.as_ptr()];
			let can = instance.get_physical_device_features(gpu);
			let features = vk::PhysicalDeviceFeatures::default()
				.multi_draw_indirect(true)
				.draw_indirect_first_instance(true)
				.sampler_anisotropy(can.sampler_anisotropy != 0);
			let mut more = vk::PhysicalDeviceVulkan11Features::default().shader_draw_parameters(true);
			let mut direct = vk::PhysicalDeviceDynamicRenderingFeatures::default().dynamic_rendering(true);
			let device = instance.create_device(
				gpu,
				&vk::DeviceCreateInfo::default()
					.queue_create_infos(&queues)
					.enabled_extension_names(&wanted)
					.enabled_features(&features)
					.push_next(&mut more)
					.push_next(&mut direct),
				None,
			)?;
			let queue = device.get_device_queue(family, 0);

			let mut card = Card {
				name,
				present_mode: vk::PresentModeKHR::FIFO,
				width,
				height,
				_entry: entry,
				memory: instance.get_physical_device_memory_properties(gpu),
				nanos_per_step: about.limits.timestamp_period as f64,
				align: about.limits.min_uniform_buffer_offset_alignment.max(VALUES as u64).next_power_of_two() as usize,
				drawing: khr::dynamic_rendering::Device::new(&instance, &device),
				swapchains: khr::swapchain::Device::new(&instance, &device),
				_instance: instance,
				gpu,
				device,
				queue,
				surfaces,
				surface,
				swapchain: vk::SwapchainKHR::null(),
				color_format: vk::Format::from_raw(land.color_format),
				pictures: Vec::new(),
				drawn: Vec::new(),
				depth: Image { handle: vk::Image::null(), view: vk::ImageView::null() },
				depth_format: vk::Format::from_raw(land.depth_format),
				layout: vk::PipelineLayout::null(),
				pipelines: Vec::new(),
				see_through: land.layers.iter().map(|&layer| layer == SEE_THROUGH).collect(),
				frames: Vec::new(),
				clock: vk::QueryPool::null(),
				areas: Vec::new(),
				order: Buffer { handle: vk::Buffer::null(), memory: vk::DeviceMemory::null(), address: ptr::null_mut() },
				clear: [0.0; 4],
			};
			card.make_swapchain(land.images)?;
			card.upload(land, textures, folder, family)?;
			Ok(card)
		}
	}

	unsafe fn make_swapchain(&mut self, images: u32) -> Outcome<()> {
		unsafe {
			let can = self.surfaces.get_physical_device_surface_capabilities(self.gpu, self.surface)?;
			let size = if can.current_extent.width != u32::MAX { can.current_extent } else { vk::Extent2D { width: self.width, height: self.height } };
			if (size.width, size.height) != (self.width, self.height) {
				return Err(format!("the window is {}x{} and not {}x{}", size.width, size.height, self.width, self.height).into());
			}
			let formats = self.surfaces.get_physical_device_surface_formats(self.gpu, self.surface)?;
			let format = formats.iter().find(|format| format.format == self.color_format).ok_or("the screen can't show the client's colors")?;
			let modes = self.surfaces.get_physical_device_surface_present_modes(self.gpu, self.surface)?;
			// Without waiting for the screen, if that is possible.
			self.present_mode =
				[vk::PresentModeKHR::IMMEDIATE, vk::PresentModeKHR::MAILBOX].into_iter().find(|mode| modes.contains(mode)).unwrap_or(vk::PresentModeKHR::FIFO);
			self.swapchain = self.swapchains.create_swapchain(
				&vk::SwapchainCreateInfoKHR::default()
					.surface(self.surface)
					.min_image_count(images)
					.image_format(format.format)
					.image_color_space(format.color_space)
					.image_extent(size)
					.image_array_layers(1)
					.image_usage(vk::ImageUsageFlags::COLOR_ATTACHMENT | vk::ImageUsageFlags::SAMPLED)
					.pre_transform(can.current_transform)
					.composite_alpha(vk::CompositeAlphaFlagsKHR::OPAQUE)
					.present_mode(self.present_mode)
					.clipped(true),
				None,
			)?;
			for handle in self.swapchains.get_swapchain_images(self.swapchain)? {
				self.pictures.push(Image { handle, view: self.view(handle, self.color_format, COLOR)? });
				self.drawn.push(self.device.create_semaphore(&vk::SemaphoreCreateInfo::default(), None)?);
			}
			self.depth = self.image(
				&vk::ImageCreateInfo::default().format(self.depth_format).usage(vk::ImageUsageFlags::DEPTH_STENCIL_ATTACHMENT | vk::ImageUsageFlags::SAMPLED),
				vk::Extent2D { width: self.width, height: self.height },
				vk::ImageAspectFlags::DEPTH,
			)?;
			Ok(())
		}
	}

	pub fn images(&self) -> usize {
		self.pictures.len()
	}

	// Making things

	fn kind_of_memory(&self, needs: vk::MemoryRequirements, wanted: vk::MemoryPropertyFlags) -> Outcome<u32> {
		let kinds = &self.memory.memory_types[..self.memory.memory_type_count as usize];
		let find = |fits: &dyn Fn(vk::MemoryPropertyFlags) -> bool| {
			(0..kinds.len()).find(|&i| needs.memory_type_bits & 1 << i != 0 && fits(kinds[i].property_flags)).map(|i| i as u32)
		};
		find(&|flags| flags == wanted).or_else(|| find(&|flags| flags.contains(wanted))).ok_or_else(|| "no fitting memory".into())
	}

	unsafe fn buffer(&self, size: usize, usage: vk::BufferUsageFlags, kind: vk::MemoryPropertyFlags) -> Outcome<Buffer> {
		unsafe {
			let handle = self.device.create_buffer(&vk::BufferCreateInfo::default().size(size as u64).usage(usage), None)?;
			let needs = self.device.get_buffer_memory_requirements(handle);
			let memory = self
				.device
				.allocate_memory(&vk::MemoryAllocateInfo::default().allocation_size(needs.size).memory_type_index(self.kind_of_memory(needs, kind)?), None)?;
			self.device.bind_buffer_memory(handle, memory, 0)?;
			let address =
				if kind == SHARED { self.device.map_memory(memory, 0, vk::WHOLE_SIZE, vk::MemoryMapFlags::empty())? as *mut u8 } else { ptr::null_mut() };
			Ok(Buffer { handle, memory, address })
		}
	}

	unsafe fn free(&self, buffer: Buffer) {
		unsafe {
			self.device.destroy_buffer(buffer.handle, None);
			self.device.free_memory(buffer.memory, None);
		}
	}

	unsafe fn image(&self, about: &vk::ImageCreateInfo, size: vk::Extent2D, aspect: vk::ImageAspectFlags) -> Outcome<Image> {
		unsafe {
			let mut about = about.image_type(vk::ImageType::TYPE_2D).extent(size.into()).array_layers(1).samples(vk::SampleCountFlags::TYPE_1);
			about.mip_levels = about.mip_levels.max(1);
			let handle = self.device.create_image(&about, None)?;
			let needs = self.device.get_image_memory_requirements(handle);
			let memory = self
				.device
				.allocate_memory(&vk::MemoryAllocateInfo::default().allocation_size(needs.size).memory_type_index(self.kind_of_memory(needs, CARD)?), None)?;
			self.device.bind_image_memory(handle, memory, 0)?;
			let all = vk::ImageSubresourceRange { aspect_mask: aspect, level_count: about.mip_levels, ..COLOR };
			Ok(Image { handle, view: self.view(handle, about.format, all)? })
		}
	}

	unsafe fn view(&self, image: vk::Image, format: vk::Format, range: vk::ImageSubresourceRange) -> Result<vk::ImageView, vk::Result> {
		let about = vk::ImageViewCreateInfo::default().image(image).view_type(vk::ImageViewType::TYPE_2D).format(format).subresource_range(range);
		unsafe { self.device.create_image_view(&about, None) }
	}

	/// Has the card do something right now, and waits for it.
	unsafe fn now(&self, pool: vk::CommandPool, work: impl FnOnce(vk::CommandBuffer)) -> Outcome<()> {
		unsafe {
			let commands = self.device.allocate_command_buffers(&vk::CommandBufferAllocateInfo::default().command_pool(pool).command_buffer_count(1))?;
			self.device.begin_command_buffer(commands[0], &vk::CommandBufferBeginInfo::default().flags(vk::CommandBufferUsageFlags::ONE_TIME_SUBMIT))?;
			work(commands[0]);
			self.device.end_command_buffer(commands[0])?;
			self.device.queue_submit(self.queue, &[vk::SubmitInfo::default().command_buffers(&commands)], vk::Fence::null())?;
			self.device.queue_wait_idle(self.queue)?;
			self.device.free_command_buffers(pool, &commands);
			Ok(())
		}
	}

	/// Makes a buffer in the memory of the card and fills it.
	unsafe fn filled(&self, pool: vk::CommandPool, transfer: &Buffer, bytes: &[u8], usage: vk::BufferUsageFlags) -> Outcome<vk::Buffer> {
		unsafe {
			if bytes.is_empty() {
				return Ok(vk::Buffer::null());
			}
			let buffer = self.buffer(bytes.len(), usage | vk::BufferUsageFlags::TRANSFER_DST, CARD)?;
			for (i, piece) in bytes.chunks(PIECE).enumerate() {
				ptr::copy_nonoverlapping(piece.as_ptr(), transfer.address, piece.len());
				let copy = vk::BufferCopy { src_offset: 0, dst_offset: (i * PIECE) as u64, size: piece.len() as u64 };
				self.now(pool, |commands| self.device.cmd_copy_buffer(commands, transfer.handle, buffer.handle, &[copy]))?;
			}
			Ok(buffer.handle)
		}
	}

	unsafe fn texture(&self, pool: vk::CommandPool, transfer: &Buffer, bytes: &[u8], texture: &Texture) -> Outcome<Image> {
		unsafe {
			let levels = texture.levels.len() as u32;
			let image = self.image(
				&vk::ImageCreateInfo::default()
					.format(vk::Format::from_raw(texture.format))
					.mip_levels(levels)
					.usage(vk::ImageUsageFlags::SAMPLED | vk::ImageUsageFlags::TRANSFER_DST),
				vk::Extent2D { width: texture.width, height: texture.height },
				vk::ImageAspectFlags::COLOR,
			)?;
			let all = vk::ImageSubresourceRange { level_count: levels, ..COLOR };
			let mut copies = Vec::new();
			let mut at = 0;
			for (level, piece) in texture.levels.iter().enumerate() {
				ptr::copy_nonoverlapping(bytes[piece.clone()].as_ptr(), transfer.address.add(at), piece.len());
				let size = vk::Extent3D { width: (texture.width >> level).max(1), height: (texture.height >> level).max(1), depth: 1 };
				let part =
					vk::ImageSubresourceLayers { aspect_mask: vk::ImageAspectFlags::COLOR, mip_level: level as u32, base_array_layer: 0, layer_count: 1 };
				copies.push(vk::BufferImageCopy::default().buffer_offset(at as u64).image_subresource(part).image_extent(size));
				at += piece.len();
			}
			self.now(pool, |commands| {
				let ready = vk::ImageMemoryBarrier::default()
					.image(image.handle)
					.subresource_range(all)
					.dst_access_mask(vk::AccessFlags::TRANSFER_WRITE)
					.new_layout(vk::ImageLayout::TRANSFER_DST_OPTIMAL);
				self.barrier(commands, vk::PipelineStageFlags::TOP_OF_PIPE, vk::PipelineStageFlags::TRANSFER, &[ready]);
				self.device.cmd_copy_buffer_to_image(commands, transfer.handle, image.handle, vk::ImageLayout::TRANSFER_DST_OPTIMAL, &copies);
				let done = ready
					.src_access_mask(vk::AccessFlags::TRANSFER_WRITE)
					.dst_access_mask(vk::AccessFlags::SHADER_READ)
					.old_layout(vk::ImageLayout::TRANSFER_DST_OPTIMAL)
					.new_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL);
				self.barrier(commands, vk::PipelineStageFlags::TRANSFER, vk::PipelineStageFlags::ALL_GRAPHICS, &[done]);
			})?;
			Ok(image)
		}
	}

	/// Brings the land and the textures to the card, and prepares everything else that a frame needs.
	unsafe fn upload(&mut self, land: &Land, textures: &Textures, folder: &Path, family: u32) -> Outcome<()> {
		unsafe {
			let pool = self.device.create_command_pool(&vk::CommandPoolCreateInfo::default().queue_family_index(family), None)?;
			let transfer = self.buffer(PIECE, vk::BufferUsageFlags::TRANSFER_SRC, SHARED)?;
			for area in &land.areas {
				let corners = area.corners.iter();
				let corners: Result<_, _> =
					corners.map(|piece| self.filled(pool, &transfer, &land.bytes[piece.clone()], vk::BufferUsageFlags::VERTEX_BUFFER)).collect();
				let order = self.filled(pool, &transfer, &land.bytes[area.order.clone()], vk::BufferUsageFlags::INDEX_BUFFER)?;
				self.areas.push(AreaBuffers { corner: area.corner.map(|at| at as f64), corners: corners?, order });
			}
			let order: Vec<u8> =
				(0..65536u32 / 4).flat_map(|face| [0, 1, 2, 0, 2, 3].map(|corner| (face * 4 + corner) as u16)).flat_map(u16::to_le_bytes).collect();
			self.order.handle = self.filled(pool, &transfer, &order, vk::BufferUsageFlags::INDEX_BUFFER)?;
			let places = self.buffer(land.areas.len() * PLACES, vk::BufferUsageFlags::UNIFORM_BUFFER, SHARED)?;
			for (i, area) in land.areas.iter().enumerate() {
				ptr::copy_nonoverlapping(land.bytes[area.places.clone()].as_ptr(), places.address.add(i * PLACES), PLACES);
			}
			let blocks = self.texture(pool, &transfer, &textures.bytes, &textures.blocks)?;
			let light = self.texture(pool, &transfer, &textures.bytes, &textures.light)?;
			self.free(transfer);
			self.device.destroy_command_pool(pool, None);

			let sharp = textures.anisotropy > 0;
			let about = vk::SamplerCreateInfo::default()
				.mag_filter(vk::Filter::LINEAR)
				.min_filter(vk::Filter::LINEAR)
				.mipmap_mode(vk::SamplerMipmapMode::LINEAR)
				.address_mode_u(vk::SamplerAddressMode::CLAMP_TO_EDGE)
				.address_mode_v(vk::SamplerAddressMode::CLAMP_TO_EDGE);
			let block_sampler = self.device.create_sampler(
				&about.max_lod(textures.blocks.levels.len() as f32 - 1.0).anisotropy_enable(sharp).max_anisotropy(textures.anisotropy.max(1) as f32),
				None,
			)?;
			let light_sampler = self.device.create_sampler(&about, None)?;

			let binding =
				|number, kind, stages| vk::DescriptorSetLayoutBinding::default().binding(number).descriptor_type(kind).descriptor_count(1).stage_flags(stages);
			let (moving, texture) = (vk::DescriptorType::UNIFORM_BUFFER_DYNAMIC, vk::DescriptorType::COMBINED_IMAGE_SAMPLER);
			let bindings = [
				binding(0, moving, vk::ShaderStageFlags::VERTEX),
				binding(1, moving, vk::ShaderStageFlags::ALL_GRAPHICS),
				binding(2, moving, vk::ShaderStageFlags::VERTEX),
				binding(3, texture, vk::ShaderStageFlags::FRAGMENT),
				binding(4, texture, vk::ShaderStageFlags::VERTEX | vk::ShaderStageFlags::FRAGMENT),
			];
			let set_layouts = [self.device.create_descriptor_set_layout(&vk::DescriptorSetLayoutCreateInfo::default().bindings(&bindings), None)?];
			let push = [vk::PushConstantRange { stage_flags: vk::ShaderStageFlags::VERTEX, offset: 0, size: 12 }];
			self.layout =
				self.device.create_pipeline_layout(&vk::PipelineLayoutCreateInfo::default().set_layouts(&set_layouts).push_constant_ranges(&push), None)?;
			let shaders = [self.shader(&folder.join("terrain.vert.spv"))?, self.shader(&folder.join("terrain.frag.spv"))?];
			self.pipelines = self.see_through.iter().map(|&see_through| self.pipeline(shaders, see_through)).collect::<Result<_, _>>()?;

			let frames = land.frames as u32;
			let sizes =
				[vk::DescriptorPoolSize { ty: moving, descriptor_count: 3 * frames }, vk::DescriptorPoolSize { ty: texture, descriptor_count: 2 * frames }];
			let sets = self.device.create_descriptor_pool(&vk::DescriptorPoolCreateInfo::default().max_sets(frames).pool_sizes(&sizes), None)?;
			for _ in 0..frames {
				let about = vk::CommandPoolCreateInfo::default().queue_family_index(family).flags(vk::CommandPoolCreateFlags::RESET_COMMAND_BUFFER);
				let pool = self.device.create_command_pool(&about, None)?;
				let commands = self.device.allocate_command_buffers(&vk::CommandBufferAllocateInfo::default().command_pool(pool).command_buffer_count(1))?[0];
				let values = self.buffer(land.layers.len() * 2 * self.align, vk::BufferUsageFlags::UNIFORM_BUFFER, SHARED)?;
				let list =
					self.buffer(land.areas.len() * land.layers.len() * SECTIONS * SIDES * STRIDE as usize, vk::BufferUsageFlags::INDIRECT_BUFFER, SHARED)?;
				let set = self.device.allocate_descriptor_sets(&vk::DescriptorSetAllocateInfo::default().descriptor_pool(sets).set_layouts(&set_layouts))?[0];
				let buffers = [(values.handle, VALUES), (values.handle, VALUES), (places.handle, PLACES)]
					.map(|(buffer, size)| [vk::DescriptorBufferInfo { buffer, offset: 0, range: size as u64 }]);
				let images = [(block_sampler, blocks.view), (light_sampler, light.view)]
					.map(|(sampler, image_view)| [vk::DescriptorImageInfo { sampler, image_view, image_layout: vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL }]);
				let mut writes: Vec<_> = (0..5)
					.map(|i| vk::WriteDescriptorSet::default().dst_set(set).dst_binding(i).descriptor_type(bindings[i as usize].descriptor_type))
					.collect();
				for i in 0..3 {
					writes[i] = writes[i].buffer_info(&buffers[i]);
				}
				for i in 0..2 {
					writes[3 + i] = writes[3 + i].image_info(&images[i]);
				}
				self.device.update_descriptor_sets(&writes, &[]);
				self.frames.push(Frame {
					pool,
					commands,
					done: self.device.create_fence(&vk::FenceCreateInfo::default().flags(vk::FenceCreateFlags::SIGNALED), None)?,
					free: self.device.create_semaphore(&vk::SemaphoreCreateInfo::default(), None)?,
					values,
					list,
					set,
					started: false,
				});
			}
			self.clock =
				self.device.create_query_pool(&vk::QueryPoolCreateInfo::default().query_type(vk::QueryType::TIMESTAMP).query_count(frames * MARKS), None)?;
			Ok(())
		}
	}

	unsafe fn shader(&self, file: &Path) -> Outcome<vk::ShaderModule> {
		let code: Vec<u32> = fs::read(file)?.chunks_exact(4).map(|word| u32::from_le_bytes(word.try_into().unwrap())).collect();
		Ok(unsafe { self.device.create_shader_module(&vk::ShaderModuleCreateInfo::default().code(&code), None)? })
	}

	unsafe fn pipeline(&self, shaders: [vk::ShaderModule; 2], see_through: bool) -> Result<vk::Pipeline, vk::Result> {
		let stage = |module, stage| vk::PipelineShaderStageCreateInfo::default().stage(stage).module(module).name(c"main");
		let stages = [stage(shaders[0], vk::ShaderStageFlags::VERTEX), stage(shaders[1], vk::ShaderStageFlags::FRAGMENT)];
		let corners = [vk::VertexInputBindingDescription { binding: 0, stride: 16, input_rate: vk::VertexInputRate::VERTEX }];
		let part = |location, format, offset| vk::VertexInputAttributeDescription { location, binding: 0, format, offset };
		// Place, place on the texture, color.
		let parts = [part(0, vk::Format::R16G16B16A16_SINT, 0), part(1, vk::Format::R16G16_UINT, 8), part(2, vk::Format::R32_UINT, 12)];
		let input = vk::PipelineVertexInputStateCreateInfo::default().vertex_binding_descriptions(&corners).vertex_attribute_descriptions(&parts);
		let assembly = vk::PipelineInputAssemblyStateCreateInfo::default().topology(vk::PrimitiveTopology::TRIANGLE_LIST);
		let viewport = vk::PipelineViewportStateCreateInfo::default().viewport_count(1).scissor_count(1);
		let raster = vk::PipelineRasterizationStateCreateInfo::default()
			.cull_mode(vk::CullModeFlags::BACK)
			.front_face(vk::FrontFace::COUNTER_CLOCKWISE)
			.depth_bias_enable(true)
			.line_width(1.0);
		let samples = vk::PipelineMultisampleStateCreateInfo::default().rasterization_samples(vk::SampleCountFlags::TYPE_1);
		let depth = vk::PipelineDepthStencilStateCreateInfo::default()
			.depth_test_enable(true)
			.depth_write_enable(true)
			.depth_compare_op(vk::CompareOp::LESS_OR_EQUAL)
			.max_depth_bounds(1.0);
		let mut blend = vk::PipelineColorBlendAttachmentState::default().color_write_mask(vk::ColorComponentFlags::RGBA);
		if see_through {
			blend = blend
				.blend_enable(true)
				.src_color_blend_factor(vk::BlendFactor::SRC_ALPHA)
				.dst_color_blend_factor(vk::BlendFactor::ONE_MINUS_SRC_ALPHA)
				.src_alpha_blend_factor(vk::BlendFactor::ONE)
				.dst_alpha_blend_factor(vk::BlendFactor::ONE_MINUS_SRC_ALPHA);
		}
		let blends = [blend];
		let blending = vk::PipelineColorBlendStateCreateInfo::default().attachments(&blends);
		let states = [vk::DynamicState::VIEWPORT, vk::DynamicState::SCISSOR, vk::DynamicState::DEPTH_BIAS];
		let dynamic = vk::PipelineDynamicStateCreateInfo::default().dynamic_states(&states);
		let formats = [self.color_format];
		let mut target = vk::PipelineRenderingCreateInfo::default().color_attachment_formats(&formats).depth_attachment_format(self.depth_format);
		let about = vk::GraphicsPipelineCreateInfo::default()
			.stages(&stages)
			.vertex_input_state(&input)
			.input_assembly_state(&assembly)
			.viewport_state(&viewport)
			.rasterization_state(&raster)
			.multisample_state(&samples)
			.depth_stencil_state(&depth)
			.color_blend_state(&blending)
			.dynamic_state(&dynamic)
			.layout(self.layout)
			.push_next(&mut target);
		match unsafe { self.device.create_graphics_pipelines(vk::PipelineCache::null(), &[about], None) } {
			Ok(made) => Ok(made[0]),
			Err((_, error)) => Err(error),
		}
	}

	// Every frame

	/// Waits until the card is done with the frame that was here before.
	pub fn wait(&mut self, frame: usize) -> Result<(), vk::Result> {
		unsafe { self.device.wait_for_fences(&[self.frames[frame].done], true, u64::MAX) }
	}

	/// How long the card worked on the frame that was here before, and how long it waited for a free picture before that. In its own steps.
	pub fn times(&mut self, frame: usize) -> Option<(u64, u64)> {
		if !self.frames[frame].started {
			return None;
		}
		let mut marks = [0u64; MARKS as usize];
		unsafe { self.device.get_query_pool_results(self.clock, frame as u32 * MARKS, &mut marks, vk::QueryResultFlags::TYPE_64) }.ok()?;
		Some((marks[2].wrapping_sub(marks[1]), marks[1].wrapping_sub(marks[0])))
	}

	/// Asks the screen for the number of a picture to draw into.
	pub fn acquire(&mut self, frame: usize) -> Result<usize, vk::Result> {
		let (picture, _) = unsafe { self.swapchains.acquire_next_image(self.swapchain, u64::MAX, self.frames[frame].free, vk::Fence::null()) }?;
		Ok(picture as usize)
	}

	/// Where the list of what to draw goes.
	pub fn list(&self, frame: usize) -> *mut i32 {
		self.frames[frame].list.address as *mut i32
	}

	/// Writes down the camera, and the rest as it was in the client.
	pub fn values(&mut self, frame: usize, view: &View, camera: &[f32; 16]) {
		let address = self.frames[frame].values.address;
		for (i, layer) in view.layers.iter().enumerate() {
			unsafe {
				let to = address.add(i * 2 * self.align);
				ptr::copy_nonoverlapping(camera.as_ptr() as *const u8, to, 64);
				ptr::copy_nonoverlapping(layer.camera[64..].as_ptr(), to.add(64), layer.camera.len() - 64);
				ptr::copy_nonoverlapping(layer.look.as_ptr(), to.add(self.align), layer.look.len());
			}
		}
	}

	/// Writes down everything that the card has to do for this frame.
	pub fn record(&mut self, frame: usize, picture: usize, eyes: [f64; 3], batches: &[Vec<Batch>]) -> Result<(), vk::Result> {
		unsafe {
			let commands = self.frames[frame].commands;
			let mark = frame as u32 * MARKS;
			self.device.reset_command_buffer(commands, vk::CommandBufferResetFlags::empty())?;
			self.device.begin_command_buffer(commands, &vk::CommandBufferBeginInfo::default().flags(vk::CommandBufferUsageFlags::ONE_TIME_SUBMIT))?;
			self.device.cmd_reset_query_pool(commands, self.clock, mark, MARKS);
			self.device.cmd_write_timestamp(commands, vk::PipelineStageFlags::BOTTOM_OF_PIPE, self.clock, mark);
			let picture = &self.pictures[picture];
			self.begin(commands, picture);
			self.device.cmd_write_timestamp(commands, vk::PipelineStageFlags::BOTTOM_OF_PIPE, self.clock, mark + 1);
			self.land(commands, frame, eyes, batches);
			self.drawing.cmd_end_rendering(commands);
			let show = vk::ImageMemoryBarrier::default()
				.image(picture.handle)
				.subresource_range(COLOR)
				.src_access_mask(vk::AccessFlags::COLOR_ATTACHMENT_WRITE)
				.old_layout(vk::ImageLayout::COLOR_ATTACHMENT_OPTIMAL)
				.new_layout(vk::ImageLayout::PRESENT_SRC_KHR);
			self.barrier(commands, vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT, vk::PipelineStageFlags::BOTTOM_OF_PIPE, &[show]);
			self.device.cmd_write_timestamp(commands, vk::PipelineStageFlags::BOTTOM_OF_PIPE, self.clock, mark + 2);
			self.device.end_command_buffer(commands)
		}
	}

	/// Starts drawing into a picture, with nothing on it but the color of the sky.
	unsafe fn begin(&self, commands: vk::CommandBuffer, picture: &Image) {
		let area = vk::Rect2D { offset: vk::Offset2D::default(), extent: vk::Extent2D { width: self.width, height: self.height } };
		let color = vk::ImageMemoryBarrier::default()
			.image(picture.handle)
			.subresource_range(COLOR)
			.dst_access_mask(vk::AccessFlags::COLOR_ATTACHMENT_WRITE)
			.new_layout(vk::ImageLayout::COLOR_ATTACHMENT_OPTIMAL);
		let depth = vk::ImageMemoryBarrier::default()
			.image(self.depth.handle)
			.subresource_range(vk::ImageSubresourceRange { aspect_mask: self.depth_parts(), ..COLOR })
			.src_access_mask(vk::AccessFlags::DEPTH_STENCIL_ATTACHMENT_WRITE)
			.dst_access_mask(vk::AccessFlags::DEPTH_STENCIL_ATTACHMENT_READ | vk::AccessFlags::DEPTH_STENCIL_ATTACHMENT_WRITE)
			.new_layout(vk::ImageLayout::DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
		let colors = [vk::RenderingAttachmentInfo::default()
			.image_view(picture.view)
			.image_layout(vk::ImageLayout::COLOR_ATTACHMENT_OPTIMAL)
			.load_op(vk::AttachmentLoadOp::CLEAR)
			.store_op(vk::AttachmentStoreOp::STORE)
			.clear_value(vk::ClearValue { color: vk::ClearColorValue { float32: self.clear } })];
		let depths = vk::RenderingAttachmentInfo::default()
			.image_view(self.depth.view)
			.image_layout(vk::ImageLayout::DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
			.load_op(vk::AttachmentLoadOp::CLEAR)
			.store_op(vk::AttachmentStoreOp::STORE)
			.clear_value(vk::ClearValue { depth_stencil: vk::ClearDepthStencilValue { depth: 1.0, stencil: 0 } });
		unsafe {
			let output = vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT;
			let tests = vk::PipelineStageFlags::EARLY_FRAGMENT_TESTS | vk::PipelineStageFlags::LATE_FRAGMENT_TESTS;
			self.barrier(commands, output, output, &[color]);
			self.barrier(commands, tests, tests, &[depth]);
			self.drawing.cmd_begin_rendering(
				commands,
				&vk::RenderingInfo::default().render_area(area).layer_count(1).color_attachments(&colors).depth_attachment(&depths),
			);
			// Minecraft has y going up.
			let viewport =
				vk::Viewport { x: 0.0, y: self.height as f32, width: self.width as f32, height: -(self.height as f32), min_depth: 0.0, max_depth: 1.0 };
			self.device.cmd_set_viewport(commands, 0, &[viewport]);
			self.device.cmd_set_scissor(commands, 0, &[area]);
			self.device.cmd_set_depth_bias(commands, 0.0, 0.0, 0.0);
		}
	}

	unsafe fn land(&self, commands: vk::CommandBuffer, frame: usize, eyes: [f64; 3], batches: &[Vec<Batch>]) {
		let (list, set) = (self.frames[frame].list.handle, self.frames[frame].set);
		unsafe {
			for (layer, batches) in batches.iter().enumerate() {
				if batches.is_empty() {
					continue;
				}
				self.device.cmd_bind_pipeline(commands, vk::PipelineBindPoint::GRAPHICS, self.pipelines[layer]);
				if !self.see_through[layer] {
					self.device.cmd_bind_index_buffer(commands, self.order.handle, 0, vk::IndexType::UINT16);
				}
				let values = (layer * 2 * self.align) as u32;
				for batch in batches {
					let area = &self.areas[batch.area as usize];
					self.device.cmd_bind_vertex_buffers(commands, 0, &[area.corners[layer]], &[0]);
					// Corners are saved relative to the middle of the first section's quarter.
					let from: [f32; 3] = std::array::from_fn(|i| (area.corner[i] + 4.0 - eyes[i]) as f32);
					let from = slice::from_raw_parts(from.as_ptr() as *const u8, 12);
					self.device.cmd_push_constants(commands, self.layout, vk::ShaderStageFlags::VERTEX, 0, from);
					if self.see_through[layer] {
						self.device.cmd_bind_index_buffer(commands, area.order, 0, vk::IndexType::UINT16);
					}
					let offsets = [values, values + self.align as u32, batch.area * PLACES as u32];
					self.device.cmd_bind_descriptor_sets(commands, vk::PipelineBindPoint::GRAPHICS, self.layout, 0, &[set], &offsets);
					self.device.cmd_draw_indexed_indirect(commands, list, batch.first as u64 * STRIDE as u64, batch.count, STRIDE);
				}
			}
		}
	}

	pub fn submit(&mut self, frame: usize, picture: usize) -> Result<(), vk::Result> {
		let about = &mut self.frames[frame];
		about.started = true;
		let (free, drawn, commands) = ([about.free], [self.drawn[picture]], [about.commands]);
		let submit = vk::SubmitInfo::default()
			.wait_semaphores(&free)
			.wait_dst_stage_mask(&[vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT])
			.signal_semaphores(&drawn)
			.command_buffers(&commands);
		unsafe {
			self.device.reset_fences(&[about.done])?;
			self.device.queue_submit(self.queue, &[submit], about.done)
		}
	}

	pub fn present(&mut self, picture: usize) -> Result<(), vk::Result> {
		let (drawn, swapchains, pictures) = ([self.drawn[picture]], [self.swapchain], [picture as u32]);
		let about = vk::PresentInfoKHR::default().wait_semaphores(&drawn).swapchains(&swapchains).image_indices(&pictures);
		unsafe { self.swapchains.queue_present(self.queue, &about).map(|_| ()) }
	}

	/// Draws once more, but into memory. Gives back red, green and blue of each pixel.
	pub fn picture(&mut self, frame: usize, eyes: [f64; 3], batches: &[Vec<Batch>]) -> Outcome<Vec<u8>> {
		unsafe {
			self.device.device_wait_idle()?;
			let size = vk::Extent2D { width: self.width, height: self.height };
			let about =
				vk::ImageCreateInfo::default().format(self.color_format).usage(vk::ImageUsageFlags::COLOR_ATTACHMENT | vk::ImageUsageFlags::TRANSFER_SRC);
			let image = self.image(&about, size, vk::ImageAspectFlags::COLOR)?;
			let length = (self.width * self.height * 4) as usize;
			let back = self.buffer(length, vk::BufferUsageFlags::TRANSFER_DST, SHARED)?;
			self.now(self.frames[frame].pool, |commands| {
				self.begin(commands, &image);
				self.land(commands, frame, eyes, batches);
				self.drawing.cmd_end_rendering(commands);
				let done = vk::ImageMemoryBarrier::default()
					.image(image.handle)
					.subresource_range(COLOR)
					.src_access_mask(vk::AccessFlags::COLOR_ATTACHMENT_WRITE)
					.dst_access_mask(vk::AccessFlags::TRANSFER_READ)
					.old_layout(vk::ImageLayout::COLOR_ATTACHMENT_OPTIMAL)
					.new_layout(vk::ImageLayout::TRANSFER_SRC_OPTIMAL);
				self.barrier(commands, vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT, vk::PipelineStageFlags::TRANSFER, &[done]);
				let part = vk::ImageSubresourceLayers { aspect_mask: vk::ImageAspectFlags::COLOR, mip_level: 0, base_array_layer: 0, layer_count: 1 };
				let copy = vk::BufferImageCopy::default().image_subresource(part).image_extent(size.into());
				self.device.cmd_copy_image_to_buffer(commands, image.handle, vk::ImageLayout::TRANSFER_SRC_OPTIMAL, back.handle, &[copy]);
				let read = vk::MemoryBarrier::default().src_access_mask(vk::AccessFlags::TRANSFER_WRITE).dst_access_mask(vk::AccessFlags::HOST_READ);
				self.device.cmd_pipeline_barrier(
					commands,
					vk::PipelineStageFlags::TRANSFER,
					vk::PipelineStageFlags::HOST,
					vk::DependencyFlags::empty(),
					&[read],
					&[],
					&[],
				);
			})?;
			let pixels = slice::from_raw_parts(back.address, length);
			let blue_first = self.color_format == vk::Format::B8G8R8A8_UNORM;
			let colors =
				pixels.chunks_exact(4).flat_map(|pixel| if blue_first { [pixel[2], pixel[1], pixel[0]] } else { [pixel[0], pixel[1], pixel[2]] }).collect();
			self.free(back);
			Ok(colors)
		}
	}

	unsafe fn barrier(&self, commands: vk::CommandBuffer, before: vk::PipelineStageFlags, after: vk::PipelineStageFlags, images: &[vk::ImageMemoryBarrier]) {
		unsafe { self.device.cmd_pipeline_barrier(commands, before, after, vk::DependencyFlags::empty(), &[], &[], images) }
	}

	fn depth_parts(&self) -> vk::ImageAspectFlags {
		match self.depth_format {
			vk::Format::D24_UNORM_S8_UINT | vk::Format::D32_SFLOAT_S8_UINT => vk::ImageAspectFlags::DEPTH | vk::ImageAspectFlags::STENCIL,
			_ => vk::ImageAspectFlags::DEPTH,
		}
	}
}

impl Drop for Card {
	/// The driver takes back everything together with the program. It only must not be busy with it.
	fn drop(&mut self) {
		let _ = unsafe { self.device.device_wait_idle() };
	}
}
