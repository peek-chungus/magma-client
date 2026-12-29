package small;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.IntPredicate;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.KHRDynamicRendering.*;
import static org.lwjgl.vulkan.KHRSurface.*;
import static org.lwjgl.vulkan.KHRSwapchain.*;
import static org.lwjgl.vulkan.VK12.*;

/** Everything that talks to the graphics card. It gets the same programs, textures, corners and kinds of memory as from the client. */
final class Card {
	/** Memory that only the card can reach, and memory of the computer that the card can read. These are the client's kinds. */
	private static final int CARD = VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, SHARED = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
	private static final int PIECE = 64 << 20;
	/** The camera with a number, and fog and textures. */
	private static final int VALUES = 68;
	/** Start of the frame, when the screen gave back a picture, and the end. */
	private static final int MARKS = 3;

	/** @param address where it is in the memory of this program, or 0 */
	private record Buffer(long handle, long memory, long address) {}

	private record Image(long handle, long view) {}

	/** What a frame needs for itself, because the card still draws the last one. */
	private static final class Frame {
		long pool;
		VkCommandBuffer commands;
		/** The card is done with this frame. */
		long done;
		/** The screen has given back the picture that this frame draws into. */
		long free;
		Buffer values, list;
		long set;
		boolean started;
	}

	/** @param corners one for each layer */
	private record AreaBuffers(double x, double y, double z, long[] corners, long order) {}

	final String name;
	String presentMode;
	final int width, height;
	private final VkPhysicalDevice gpu;
	private final VkPhysicalDeviceMemoryProperties memory = VkPhysicalDeviceMemoryProperties.calloc();
	final double nanosPerStep;
	private final int align;
	private final VkDevice device;
	private final VkQueue queue;
	private final int family;
	private final long surface;
	private long swapchain;
	private final int colorFormat, depthFormat;
	private Image[] pictures;
	/** For each picture: the card has finished drawing it. */
	private long[] drawn;
	private Image depth;
	private long layout;
	private final long[] pipelines;
	private final boolean[] seeThrough;
	private final Frame[] frames;
	private long clock;
	private final AreaBuffers[] areas;
	/** The corners of a face in the order 0 1 2, 0 2 3, for many faces. */
	private long order;
	float[] clear = new float[4];
	private final long[] times = new long[MARKS];

	private static void check(int result) {
		if (result != VK_SUCCESS && result != VK_SUBOPTIMAL_KHR) throw new IllegalStateException("Vulkan said " + result);
	}

	Card(Window window, Files.Land land, Files.Textures textures, Path folder, int width, int height, boolean check) throws IOException {
		this.width = width;
		this.height = height;
		colorFormat = land.colorFormat;
		depthFormat = land.depthFormat;
		pipelines = new long[land.layers.length];
		seeThrough = new boolean[land.layers.length];
		for (int i = 0; i < seeThrough.length; i++) seeThrough[i] = land.layers[i] == Files.SEE_THROUGH;
		frames = new Frame[land.frames];
		areas = new AreaBuffers[land.areas.length];
		try (MemoryStack stack = stackPush()) {
			PointerBuffer pointer = stack.mallocPointer(1);
			VkApplicationInfo app = VkApplicationInfo.calloc(stack).sType$Default().apiVersion(VK_API_VERSION_1_2);
			VkInstanceCreateInfo about = VkInstanceCreateInfo.calloc(stack).sType$Default().pApplicationInfo(app).ppEnabledExtensionNames(window.extensions());
			if (check) about.ppEnabledLayerNames(stack.pointers(stack.UTF8("VK_LAYER_KHRONOS_validation")));
			check(vkCreateInstance(about, null, pointer));
			VkInstance instance = new VkInstance(pointer.get(0), about);
			surface = window.surface(instance);

			IntBuffer count = stack.mallocInt(1);
			check(vkEnumeratePhysicalDevices(instance, count, null));
			PointerBuffer gpus = stack.mallocPointer(count.get(0));
			check(vkEnumeratePhysicalDevices(instance, count, gpus));
			VkPhysicalDevice best = null;
			VkPhysicalDeviceProperties properties = VkPhysicalDeviceProperties.malloc(stack);
			for (int i = 0; i < gpus.capacity(); i++) {
				VkPhysicalDevice next = new VkPhysicalDevice(gpus.get(i), instance);
				vkGetPhysicalDeviceProperties(next, properties);
				if (best == null || properties.deviceType() == VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU) best = next;
				if (properties.deviceType() == VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU) break;
			}
			gpu = best;
			if (gpu == null) throw new IllegalStateException("no graphics card");
			vkGetPhysicalDeviceProperties(gpu, properties);
			vkGetPhysicalDeviceMemoryProperties(gpu, memory);
			name = properties.deviceNameString();
			nanosPerStep = properties.limits().timestampPeriod();
			align = Integer.highestOneBit(Math.max((int) properties.limits().minUniformBufferOffsetAlignment(), VALUES) * 2 - 1);
			family = family(stack);

			VkDeviceQueueCreateInfo.Buffer queues = VkDeviceQueueCreateInfo.calloc(1, stack).sType$Default().queueFamilyIndex(family).pQueuePriorities(stack.floats(1));
			VkPhysicalDeviceFeatures can = VkPhysicalDeviceFeatures.malloc(stack);
			vkGetPhysicalDeviceFeatures(gpu, can);
			VkPhysicalDeviceFeatures features = VkPhysicalDeviceFeatures.calloc(stack).multiDrawIndirect(true).drawIndirectFirstInstance(true).samplerAnisotropy(can.samplerAnisotropy());
			VkDeviceCreateInfo wanted = VkDeviceCreateInfo.calloc(stack).sType$Default().pQueueCreateInfos(queues).pEnabledFeatures(features)
					.ppEnabledExtensionNames(stack.pointers(stack.UTF8(VK_KHR_SWAPCHAIN_EXTENSION_NAME), stack.UTF8(VK_KHR_DYNAMIC_RENDERING_EXTENSION_NAME)))
					.pNext(VkPhysicalDeviceVulkan11Features.calloc(stack).sType$Default().shaderDrawParameters(true))
					.pNext(VkPhysicalDeviceDynamicRenderingFeaturesKHR.calloc(stack).sType$Default().dynamicRendering(true));
			check(vkCreateDevice(gpu, wanted, null, pointer));
			device = new VkDevice(pointer.get(0), gpu, wanted);
			vkGetDeviceQueue(device, family, 0, pointer);
			queue = new VkQueue(pointer.get(0), device);
		}
		makeSwapchain(land.images);
		upload(land, textures, folder);
	}

	private int family(MemoryStack stack) {
		IntBuffer count = stack.mallocInt(1);
		vkGetPhysicalDeviceQueueFamilyProperties(gpu, count, null);
		VkQueueFamilyProperties.Buffer families = VkQueueFamilyProperties.malloc(count.get(0), stack);
		vkGetPhysicalDeviceQueueFamilyProperties(gpu, count, families);
		for (int i = 0; i < families.capacity(); i++) {
			check(vkGetPhysicalDeviceSurfaceSupportKHR(gpu, i, surface, count));
			if ((families.get(i).queueFlags() & VK_QUEUE_GRAPHICS_BIT) != 0 && count.get(0) != 0) return i;
		}
		throw new IllegalStateException("this card can't draw into a window");
	}

	private void makeSwapchain(int images) {
		try (MemoryStack stack = stackPush()) {
			VkSurfaceCapabilitiesKHR can = VkSurfaceCapabilitiesKHR.malloc(stack);
			check(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(gpu, surface, can));
			VkExtent2D size = can.currentExtent().width() != -1 ? can.currentExtent() : VkExtent2D.malloc(stack).set(width, height);
			if (size.width() != width || size.height() != height) {
				throw new IllegalStateException("the window is " + size.width() + "x" + size.height() + " and not " + width + "x" + height);
			}
			IntBuffer count = stack.mallocInt(1);
			check(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu, surface, count, null));
			VkSurfaceFormatKHR.Buffer formats = VkSurfaceFormatKHR.malloc(count.get(0), stack);
			check(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu, surface, count, formats));
			VkSurfaceFormatKHR format = formats.stream().filter(one -> one.format() == colorFormat).findFirst()
					.orElseThrow(() -> new IllegalStateException("the screen can't show the client's colors"));
			check(vkGetPhysicalDeviceSurfacePresentModesKHR(gpu, surface, count, null));
			IntBuffer modes = stack.mallocInt(count.get(0));
			check(vkGetPhysicalDeviceSurfacePresentModesKHR(gpu, surface, count, modes));
			// Without waiting for the screen, if that is possible.
			int mode = VK_PRESENT_MODE_FIFO_KHR;
			for (int i = 0; i < modes.capacity(); i++) {
				if (modes.get(i) == VK_PRESENT_MODE_IMMEDIATE_KHR || modes.get(i) == VK_PRESENT_MODE_MAILBOX_KHR && mode != VK_PRESENT_MODE_IMMEDIATE_KHR) mode = modes.get(i);
			}
			presentMode = mode == VK_PRESENT_MODE_IMMEDIATE_KHR ? "IMMEDIATE" : mode == VK_PRESENT_MODE_MAILBOX_KHR ? "MAILBOX" : "FIFO";
			LongBuffer handle = stack.mallocLong(1);
			check(vkCreateSwapchainKHR(device, VkSwapchainCreateInfoKHR.calloc(stack).sType$Default()
					.surface(surface)
					.minImageCount(images)
					.imageFormat(format.format())
					.imageColorSpace(format.colorSpace())
					.imageExtent(size)
					.imageArrayLayers(1)
					.imageUsage(VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT)
					.preTransform(can.currentTransform())
					.compositeAlpha(VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
					.presentMode(mode)
					.clipped(true), null, handle));
			swapchain = handle.get(0);
			check(vkGetSwapchainImagesKHR(device, swapchain, count, null));
			LongBuffer handles = stack.mallocLong(count.get(0));
			check(vkGetSwapchainImagesKHR(device, swapchain, count, handles));
			pictures = new Image[handles.capacity()];
			drawn = new long[pictures.length];
			for (int i = 0; i < pictures.length; i++) {
				pictures[i] = new Image(handles.get(i), view(handles.get(i), colorFormat, VK_IMAGE_ASPECT_COLOR_BIT, 1));
				drawn[i] = semaphore();
			}
		}
		depth = image(depthFormat, VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT, width, height, 1, VK_IMAGE_ASPECT_DEPTH_BIT);
	}

	int images() {
		return pictures.length;
	}

	// Making things

	private long semaphore() {
		try (MemoryStack stack = stackPush()) {
			LongBuffer handle = stack.mallocLong(1);
			check(vkCreateSemaphore(device, VkSemaphoreCreateInfo.calloc(stack).sType$Default(), null, handle));
			return handle.get(0);
		}
	}

	private long allocate(VkMemoryRequirements needs, int wanted, MemoryStack stack) {
		int kind = kindOfMemory(needs, flags -> flags == wanted);
		if (kind < 0) kind = kindOfMemory(needs, flags -> (flags & wanted) == wanted);
		if (kind < 0) throw new IllegalStateException("no fitting memory");
		LongBuffer handle = stack.mallocLong(1);
		check(vkAllocateMemory(device, VkMemoryAllocateInfo.calloc(stack).sType$Default().allocationSize(needs.size()).memoryTypeIndex(kind), null, handle));
		return handle.get(0);
	}

	private int kindOfMemory(VkMemoryRequirements needs, IntPredicate fits) {
		for (int i = 0; i < memory.memoryTypeCount(); i++) {
			if ((needs.memoryTypeBits() & 1 << i) != 0 && fits.test(memory.memoryTypes(i).propertyFlags())) return i;
		}
		return -1;
	}

	private Buffer buffer(long size, int usage, int kind) {
		try (MemoryStack stack = stackPush()) {
			LongBuffer handle = stack.mallocLong(1);
			check(vkCreateBuffer(device, VkBufferCreateInfo.calloc(stack).sType$Default().size(size).usage(usage), null, handle));
			VkMemoryRequirements needs = VkMemoryRequirements.malloc(stack);
			vkGetBufferMemoryRequirements(device, handle.get(0), needs);
			long memory = allocate(needs, kind, stack);
			check(vkBindBufferMemory(device, handle.get(0), memory, 0));
			PointerBuffer address = stack.callocPointer(1);
			if (kind == SHARED) check(vkMapMemory(device, memory, 0, VK_WHOLE_SIZE, 0, address));
			return new Buffer(handle.get(0), memory, address.get(0));
		}
	}

	private void free(Buffer buffer) {
		vkDestroyBuffer(device, buffer.handle, null);
		vkFreeMemory(device, buffer.memory, null);
	}

	private Image image(int format, int usage, int width, int height, int levels, int aspect) {
		try (MemoryStack stack = stackPush()) {
			LongBuffer handle = stack.mallocLong(1);
			check(vkCreateImage(device, VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D).format(format).usage(usage)
					.extent(size -> size.set(width, height, 1)).mipLevels(levels).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT), null, handle));
			VkMemoryRequirements needs = VkMemoryRequirements.malloc(stack);
			vkGetImageMemoryRequirements(device, handle.get(0), needs);
			check(vkBindImageMemory(device, handle.get(0), allocate(needs, CARD, stack), 0));
			return new Image(handle.get(0), view(handle.get(0), format, aspect, levels));
		}
	}

	private long view(long image, int format, int aspect, int levels) {
		try (MemoryStack stack = stackPush()) {
			LongBuffer handle = stack.mallocLong(1);
			check(vkCreateImageView(device, VkImageViewCreateInfo.calloc(stack).sType$Default().image(image).viewType(VK_IMAGE_VIEW_TYPE_2D).format(format)
					.subresourceRange(range -> range.set(aspect, 0, levels, 0, 1)), null, handle));
			return handle.get(0);
		}
	}

	private long pool(int flags) {
		try (MemoryStack stack = stackPush()) {
			LongBuffer handle = stack.mallocLong(1);
			check(vkCreateCommandPool(device, VkCommandPoolCreateInfo.calloc(stack).sType$Default().queueFamilyIndex(family).flags(flags), null, handle));
			return handle.get(0);
		}
	}

	private VkCommandBuffer commands(long pool) {
		try (MemoryStack stack = stackPush()) {
			PointerBuffer handle = stack.mallocPointer(1);
			check(vkAllocateCommandBuffers(device, VkCommandBufferAllocateInfo.calloc(stack).sType$Default().commandPool(pool).commandBufferCount(1), handle));
			return new VkCommandBuffer(handle.get(0), device);
		}
	}

	/** Has the card do something right now, and waits for it. */
	private void now(long pool, Consumer<VkCommandBuffer> work) {
		try (MemoryStack stack = stackPush()) {
			VkCommandBuffer commands = commands(pool);
			check(vkBeginCommandBuffer(commands, VkCommandBufferBeginInfo.calloc(stack).sType$Default().flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)));
			work.accept(commands);
			check(vkEndCommandBuffer(commands));
			check(vkQueueSubmit(queue, VkSubmitInfo.calloc(stack).sType$Default().pCommandBuffers(stack.pointers(commands)), VK_NULL_HANDLE));
			check(vkQueueWaitIdle(queue));
			vkFreeCommandBuffers(device, pool, commands);
		}
	}

	/** Makes a buffer in the memory of the card and fills it. */
	private long filled(long pool, Buffer transfer, long from, long length, int usage) {
		if (length == 0) return VK_NULL_HANDLE;
		Buffer buffer = buffer(length, usage | VK_BUFFER_USAGE_TRANSFER_DST_BIT, CARD);
		for (long done = 0; done < length; done += PIECE) {
			long at = done, now = Math.min(length - done, PIECE);
			MemoryUtil.memCopy(from + at, transfer.address, now);
			now(pool, commands -> {
				try (MemoryStack stack = stackPush()) {
					vkCmdCopyBuffer(commands, transfer.handle, buffer.handle, VkBufferCopy.calloc(1, stack).dstOffset(at).size(now));
				}
			});
		}
		return buffer.handle;
	}

	private Image texture(long pool, Buffer transfer, long bytes, Files.Texture texture) {
		int levels = texture.levels().length;
		Image image = image(texture.format(), VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT, texture.width(), texture.height(), levels, VK_IMAGE_ASPECT_COLOR_BIT);
		try (MemoryStack stack = stackPush()) {
			VkBufferImageCopy.Buffer copies = VkBufferImageCopy.calloc(levels, stack);
			long at = 0;
			for (int i = 0; i < levels; i++) {
				int level = i;
				Files.Piece piece = texture.levels()[level];
				MemoryUtil.memCopy(bytes + piece.from(), transfer.address + at, piece.length());
				copies.get(level).bufferOffset(at).imageSubresource(part -> part.set(VK_IMAGE_ASPECT_COLOR_BIT, level, 0, 1))
						.imageExtent(size -> size.set(Math.max(1, texture.width() >> level), Math.max(1, texture.height() >> level), 1));
				at += piece.length();
			}
			now(pool, commands -> {
				barrier(commands, image.handle, VK_IMAGE_ASPECT_COLOR_BIT, levels, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT,
						0, VK_ACCESS_TRANSFER_WRITE_BIT, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
				vkCmdCopyBufferToImage(commands, transfer.handle, image.handle, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, copies);
				barrier(commands, image.handle, VK_IMAGE_ASPECT_COLOR_BIT, levels, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_ALL_GRAPHICS_BIT,
						VK_ACCESS_TRANSFER_WRITE_BIT, VK_ACCESS_SHADER_READ_BIT, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
			});
		}
		return image;
	}

	/** Brings the land and the textures to the card, and prepares everything else that a frame needs. */
	private void upload(Files.Land land, Files.Textures textures, Path folder) throws IOException {
		long pool = pool(0), bytes = MemoryUtil.memAddress(land.bytes, 0);
		Buffer transfer = buffer(PIECE, VK_BUFFER_USAGE_TRANSFER_SRC_BIT, SHARED);
		for (int a = 0; a < areas.length; a++) {
			Files.Area area = land.areas[a];
			long[] corners = new long[land.layers.length];
			for (int i = 0; i < corners.length; i++) {
				corners[i] = filled(pool, transfer, bytes + area.corners()[i].from(), area.corners()[i].length(), VK_BUFFER_USAGE_VERTEX_BUFFER_BIT);
			}
			long order = filled(pool, transfer, bytes + area.order().from(), area.order().length(), VK_BUFFER_USAGE_INDEX_BUFFER_BIT);
			areas[a] = new AreaBuffers(area.corner()[0], area.corner()[1], area.corner()[2], corners, order);
		}
		ByteBuffer faces = MemoryUtil.memAlloc(65536 / 4 * 12);
		for (int face = 0; face < 65536; face += 4) for (int corner : new int[] {0, 1, 2, 0, 2, 3}) faces.putShort((short) (face + corner));
		order = filled(pool, transfer, MemoryUtil.memAddress(faces, 0), faces.capacity(), VK_BUFFER_USAGE_INDEX_BUFFER_BIT);
		MemoryUtil.memFree(faces);
		Buffer places = buffer((long) areas.length * Files.PLACES, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT, SHARED);
		for (int a = 0; a < areas.length; a++) MemoryUtil.memCopy(bytes + land.areas[a].places().from(), places.address + (long) a * Files.PLACES, Files.PLACES);
		long pixels = MemoryUtil.memAddress(textures.bytes(), 0);
		Image blocks = texture(pool, transfer, pixels, textures.blocks()), light = texture(pool, transfer, pixels, textures.light());
		free(transfer);
		vkDestroyCommandPool(device, pool, null);

		try (MemoryStack stack = stackPush()) {
			LongBuffer handle = stack.mallocLong(1);
			VkSamplerCreateInfo about = VkSamplerCreateInfo.calloc(stack).sType$Default().magFilter(VK_FILTER_LINEAR).minFilter(VK_FILTER_LINEAR)
					.mipmapMode(VK_SAMPLER_MIPMAP_MODE_LINEAR).addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE).addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE);
			check(vkCreateSampler(device, about, null, handle));
			long lightSampler = handle.get(0);
			check(vkCreateSampler(device, about.maxLod(textures.blocks().levels().length - 1).anisotropyEnable(textures.anisotropy() > 0)
					.maxAnisotropy(Math.max(1, textures.anisotropy())), null, handle));
			long blockSampler = handle.get(0);

			int moving = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC, texture = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
			int[] kinds = {moving, moving, moving, texture, texture};
			int[] stages = {VK_SHADER_STAGE_VERTEX_BIT, VK_SHADER_STAGE_ALL_GRAPHICS, VK_SHADER_STAGE_VERTEX_BIT, VK_SHADER_STAGE_FRAGMENT_BIT,
					VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT};
			VkDescriptorSetLayoutBinding.Buffer bindings = VkDescriptorSetLayoutBinding.calloc(kinds.length, stack);
			for (int i = 0; i < kinds.length; i++) bindings.get(i).binding(i).descriptorType(kinds[i]).descriptorCount(1).stageFlags(stages[i]);
			check(vkCreateDescriptorSetLayout(device, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(bindings), null, handle));
			long setLayout = handle.get(0);
			check(vkCreatePipelineLayout(device, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pSetLayouts(stack.longs(setLayout))
					.pPushConstantRanges(VkPushConstantRange.calloc(1, stack).stageFlags(VK_SHADER_STAGE_VERTEX_BIT).size(12)), null, handle));
			layout = handle.get(0);
			long[] shaders = {shader(folder.resolve("terrain.vert.spv")), shader(folder.resolve("terrain.frag.spv"))};
			for (int i = 0; i < pipelines.length; i++) pipelines[i] = pipeline(shaders, seeThrough[i]);

			VkDescriptorPoolSize.Buffer sizes = VkDescriptorPoolSize.calloc(2, stack);
			sizes.get(0).set(moving, 3 * frames.length);
			sizes.get(1).set(texture, 2 * frames.length);
			check(vkCreateDescriptorPool(device, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(frames.length).pPoolSizes(sizes), null, handle));
			long sets = handle.get(0);
			for (int f = 0; f < frames.length; f++) {
				Frame frame = frames[f] = new Frame();
				frame.pool = pool(VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT);
				frame.commands = commands(frame.pool);
				check(vkCreateFence(device, VkFenceCreateInfo.calloc(stack).sType$Default().flags(VK_FENCE_CREATE_SIGNALED_BIT), null, handle));
				frame.done = handle.get(0);
				frame.free = semaphore();
				frame.values = buffer((long) pipelines.length * 2 * align, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT, SHARED);
				frame.list = buffer((long) areas.length * pipelines.length * Files.SECTIONS * Files.SIDES * Draws.COMMAND, VK_BUFFER_USAGE_INDIRECT_BUFFER_BIT, SHARED);
				check(vkAllocateDescriptorSets(device, VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(sets).pSetLayouts(stack.longs(setLayout)), handle));
				frame.set = handle.get(0);
				VkWriteDescriptorSet.Buffer writes = VkWriteDescriptorSet.calloc(kinds.length, stack);
				for (int i = 0; i < kinds.length; i++) writes.get(i).sType$Default().dstSet(frame.set).dstBinding(i).descriptorType(kinds[i]).descriptorCount(1);
				long values = frame.values.handle;
				writes.get(0).pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(values).range(VALUES));
				writes.get(1).pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(values).range(VALUES));
				writes.get(2).pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(places.handle).range(Files.PLACES));
				writes.get(3).pImageInfo(VkDescriptorImageInfo.calloc(1, stack).sampler(blockSampler).imageView(blocks.view).imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL));
				writes.get(4).pImageInfo(VkDescriptorImageInfo.calloc(1, stack).sampler(lightSampler).imageView(light.view).imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL));
				vkUpdateDescriptorSets(device, writes, null);
			}
			check(vkCreateQueryPool(device, VkQueryPoolCreateInfo.calloc(stack).sType$Default().queryType(VK_QUERY_TYPE_TIMESTAMP).queryCount(frames.length * MARKS), null, handle));
			clock = handle.get(0);
		}
	}

	private long shader(Path file) throws IOException {
		byte[] bytes = java.nio.file.Files.readAllBytes(file);
		ByteBuffer code = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
		try (MemoryStack stack = stackPush()) {
			LongBuffer handle = stack.mallocLong(1);
			check(vkCreateShaderModule(device, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(code), null, handle));
			return handle.get(0);
		} finally {
			MemoryUtil.memFree(code);
		}
	}

	private long pipeline(long[] shaders, boolean seeThrough) {
		try (MemoryStack stack = stackPush()) {
			VkPipelineShaderStageCreateInfo.Buffer stages = VkPipelineShaderStageCreateInfo.calloc(2, stack);
			stages.get(0).sType$Default().stage(VK_SHADER_STAGE_VERTEX_BIT).module(shaders[0]).pName(stack.UTF8("main"));
			stages.get(1).sType$Default().stage(VK_SHADER_STAGE_FRAGMENT_BIT).module(shaders[1]).pName(stack.UTF8("main"));
			// Place, place on the texture, color.
			VkVertexInputAttributeDescription.Buffer parts = VkVertexInputAttributeDescription.calloc(3, stack);
			parts.get(0).set(0, 0, VK_FORMAT_R16G16B16A16_SINT, 0);
			parts.get(1).set(1, 0, VK_FORMAT_R16G16_UINT, 8);
			parts.get(2).set(2, 0, VK_FORMAT_R32_UINT, 12);
			VkPipelineColorBlendAttachmentState.Buffer blend = VkPipelineColorBlendAttachmentState.calloc(1, stack).colorWriteMask(0b1111);
			if (seeThrough) {
				blend.blendEnable(true).srcColorBlendFactor(VK_BLEND_FACTOR_SRC_ALPHA).dstColorBlendFactor(VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
						.srcAlphaBlendFactor(VK_BLEND_FACTOR_ONE).dstAlphaBlendFactor(VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA);
			}
			VkGraphicsPipelineCreateInfo.Buffer about = VkGraphicsPipelineCreateInfo.calloc(1, stack).sType$Default()
					.pStages(stages)
					.pVertexInputState(VkPipelineVertexInputStateCreateInfo.calloc(stack).sType$Default().pVertexAttributeDescriptions(parts)
							.pVertexBindingDescriptions(VkVertexInputBindingDescription.calloc(1, stack).stride(16).inputRate(VK_VERTEX_INPUT_RATE_VERTEX)))
					.pInputAssemblyState(VkPipelineInputAssemblyStateCreateInfo.calloc(stack).sType$Default().topology(VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST))
					.pViewportState(VkPipelineViewportStateCreateInfo.calloc(stack).sType$Default().viewportCount(1).scissorCount(1))
					.pRasterizationState(VkPipelineRasterizationStateCreateInfo.calloc(stack).sType$Default().cullMode(VK_CULL_MODE_BACK_BIT)
							.frontFace(VK_FRONT_FACE_COUNTER_CLOCKWISE).depthBiasEnable(true).lineWidth(1))
					.pMultisampleState(VkPipelineMultisampleStateCreateInfo.calloc(stack).sType$Default().rasterizationSamples(VK_SAMPLE_COUNT_1_BIT))
					.pDepthStencilState(VkPipelineDepthStencilStateCreateInfo.calloc(stack).sType$Default().depthTestEnable(true).depthWriteEnable(true)
							.depthCompareOp(VK_COMPARE_OP_LESS_OR_EQUAL).maxDepthBounds(1))
					.pColorBlendState(VkPipelineColorBlendStateCreateInfo.calloc(stack).sType$Default().pAttachments(blend))
					.pDynamicState(VkPipelineDynamicStateCreateInfo.calloc(stack).sType$Default()
							.pDynamicStates(stack.ints(VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR, VK_DYNAMIC_STATE_DEPTH_BIAS)))
					.layout(layout)
					.pNext(VkPipelineRenderingCreateInfoKHR.calloc(stack).sType$Default().colorAttachmentCount(1).pColorAttachmentFormats(stack.ints(colorFormat))
							.depthAttachmentFormat(depthFormat));
			LongBuffer handle = stack.mallocLong(1);
			check(vkCreateGraphicsPipelines(device, VK_NULL_HANDLE, about, null, handle));
			return handle.get(0);
		}
	}

	// Every frame

	/** Waits until the card is done with the frame that was here before. */
	void await(int frame) {
		check(vkWaitForFences(device, frames[frame].done, true, -1));
	}

	/** How long the card worked on the frame that was here before, and how long it waited for a free picture before that. False if there was none. */
	boolean times(int frame, Meter meter) {
		if (!frames[frame].started || vkGetQueryPoolResults(device, clock, frame * MARKS, MARKS, times, 8, VK_QUERY_RESULT_64_BIT) != VK_SUCCESS) return false;
		meter.card((times[2] - times[1]) * nanosPerStep, (times[1] - times[0]) * nanosPerStep);
		return true;
	}

	/** Asks the screen for the number of a picture to draw into. */
	int acquire(int frame) {
		try (MemoryStack stack = stackPush()) {
			IntBuffer picture = stack.mallocInt(1);
			check(vkAcquireNextImageKHR(device, swapchain, -1, frames[frame].free, VK_NULL_HANDLE, picture));
			return picture.get(0);
		}
	}

	/** Where the list of what to draw goes. */
	long list(int frame) {
		return frames[frame].list.address;
	}

	/** Writes down the camera, and the rest as it was in the client. */
	void values(int frame, Files.View view, float[] camera) {
		long address = frames[frame].values.address;
		for (int i = 0; i < view.layers().length; i++) {
			Files.Layer layer = view.layers()[i];
			long to = address + i * 2L * align;
			MemoryUtil.memFloatBuffer(to, 16).put(camera);
			MemoryUtil.memByteBuffer(to + 64, layer.camera().length - 64).put(layer.camera(), 64, layer.camera().length - 64);
			MemoryUtil.memByteBuffer(to + align, layer.look().length).put(layer.look());
		}
	}

	/** Writes down everything that the card has to do for this frame. */
	void record(int frame, int picture, double[] eyes, Draws.Batches[] batches) {
		VkCommandBuffer commands = frames[frame].commands;
		int mark = frame * MARKS;
		try (MemoryStack stack = stackPush()) {
			check(vkResetCommandBuffer(commands, 0));
			check(vkBeginCommandBuffer(commands, VkCommandBufferBeginInfo.calloc(stack).sType$Default().flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)));
			vkCmdResetQueryPool(commands, clock, mark, MARKS);
			vkCmdWriteTimestamp(commands, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, clock, mark);
			begin(commands, pictures[picture], stack);
			vkCmdWriteTimestamp(commands, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, clock, mark + 1);
			land(commands, frame, eyes, batches, stack);
			vkCmdEndRenderingKHR(commands);
			barrier(commands, pictures[picture].handle, VK_IMAGE_ASPECT_COLOR_BIT, 1, VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
					VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT, 0, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
			vkCmdWriteTimestamp(commands, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, clock, mark + 2);
			check(vkEndCommandBuffer(commands));
		}
	}

	/** Starts drawing into a picture, with nothing on it but the color of the sky. */
	private void begin(VkCommandBuffer commands, Image picture, MemoryStack stack) {
		int output = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, tests = VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT | VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT;
		barrier(commands, picture.handle, VK_IMAGE_ASPECT_COLOR_BIT, 1, output, output,
				0, VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
		barrier(commands, depth.handle, depthParts(), 1, tests, tests, VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT,
				VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
		VkRenderingAttachmentInfoKHR.Buffer colors = VkRenderingAttachmentInfoKHR.calloc(1, stack).sType$Default().imageView(picture.view)
				.imageLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL).loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR).storeOp(VK_ATTACHMENT_STORE_OP_STORE);
		colors.clearValue().color().float32().put(0, clear);
		VkRenderingAttachmentInfoKHR depths = VkRenderingAttachmentInfoKHR.calloc(stack).sType$Default().imageView(depth.view)
				.imageLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL).loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR).storeOp(VK_ATTACHMENT_STORE_OP_STORE);
		depths.clearValue().depthStencil().depth(1);
		VkRenderingInfoKHR about = VkRenderingInfoKHR.calloc(stack).sType$Default().layerCount(1).pColorAttachments(colors).pDepthAttachment(depths);
		about.renderArea().extent().set(width, height);
		vkCmdBeginRenderingKHR(commands, about);
		// Minecraft has y going up.
		vkCmdSetViewport(commands, 0, VkViewport.calloc(1, stack).y(height).width(width).height(-height).maxDepth(1));
		VkRect2D.Buffer scissor = VkRect2D.calloc(1, stack);
		scissor.extent().set(width, height);
		vkCmdSetScissor(commands, 0, scissor);
		vkCmdSetDepthBias(commands, 0, 0, 0);
	}

	private void land(VkCommandBuffer commands, int frame, double[] eyes, Draws.Batches[] layers, MemoryStack stack) {
		long list = frames[frame].list.handle;
		LongBuffer set = stack.longs(frames[frame].set), corners = stack.mallocLong(1), start = stack.longs(0);
		IntBuffer offsets = stack.mallocInt(3);
		FloatBuffer from = stack.mallocFloat(3);
		double eyesX = eyes[0], eyesY = eyes[1], eyesZ = eyes[2];
		for (int layer = 0; layer < layers.length; layer++) {
			Draws.Batches batches = layers[layer];
			if (batches.size == 0) continue;
			vkCmdBindPipeline(commands, VK_PIPELINE_BIND_POINT_GRAPHICS, pipelines[layer]);
			if (!seeThrough[layer]) vkCmdBindIndexBuffer(commands, order, 0, VK_INDEX_TYPE_UINT16);
			int values = layer * 2 * align;
			offsets.put(0, values).put(1, values + align);
			for (int i = 0; i < batches.size; i++) {
				AreaBuffers area = areas[batches.area(i)];
				vkCmdBindVertexBuffers(commands, 0, corners.put(0, area.corners[layer]), start);
				// Corners are saved relative to the middle of the first section's quarter.
				from.put(0, (float) (area.x + 4 - eyesX)).put(1, (float) (area.y + 4 - eyesY)).put(2, (float) (area.z + 4 - eyesZ));
				vkCmdPushConstants(commands, layout, VK_SHADER_STAGE_VERTEX_BIT, 0, from);
				if (seeThrough[layer]) vkCmdBindIndexBuffer(commands, area.order, 0, VK_INDEX_TYPE_UINT16);
				vkCmdBindDescriptorSets(commands, VK_PIPELINE_BIND_POINT_GRAPHICS, layout, 0, set, offsets.put(2, batches.area(i) * Files.PLACES));
				vkCmdDrawIndexedIndirect(commands, list, (long) batches.first(i) * Draws.COMMAND, batches.count(i), Draws.COMMAND);
			}
		}
	}

	void submit(int frame, int picture) {
		Frame about = frames[frame];
		about.started = true;
		try (MemoryStack stack = stackPush()) {
			check(vkResetFences(device, about.done));
			check(vkQueueSubmit(queue, VkSubmitInfo.calloc(stack).sType$Default()
					.waitSemaphoreCount(1)
					.pWaitSemaphores(stack.longs(about.free))
					.pWaitDstStageMask(stack.ints(VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT))
					.pSignalSemaphores(stack.longs(drawn[picture]))
					.pCommandBuffers(stack.pointers(about.commands)), about.done));
		}
	}

	void present(int picture) {
		try (MemoryStack stack = stackPush()) {
			check(vkQueuePresentKHR(queue, VkPresentInfoKHR.calloc(stack).sType$Default()
					.pWaitSemaphores(stack.longs(drawn[picture]))
					.swapchainCount(1)
					.pSwapchains(stack.longs(swapchain))
					.pImageIndices(stack.ints(picture))));
		}
	}

	/** Draws once more, but into memory. Gives back red, green and blue of each pixel. */
	byte[] picture(int frame, double[] eyes, Draws.Batches[] batches) {
		check(vkDeviceWaitIdle(device));
		Image image = image(colorFormat, VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT, width, height, 1, VK_IMAGE_ASPECT_COLOR_BIT);
		int length = width * height * 4;
		Buffer back = buffer(length, VK_BUFFER_USAGE_TRANSFER_DST_BIT, SHARED);
		now(frames[frame].pool, commands -> {
			try (MemoryStack stack = stackPush()) {
				begin(commands, image, stack);
				land(commands, frame, eyes, batches, stack);
				vkCmdEndRenderingKHR(commands);
				barrier(commands, image.handle, VK_IMAGE_ASPECT_COLOR_BIT, 1, VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT,
						VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT, VK_ACCESS_TRANSFER_READ_BIT, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
				vkCmdCopyImageToBuffer(commands, image.handle, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, back.handle, VkBufferImageCopy.calloc(1, stack)
						.imageSubresource(part -> part.set(VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1)).imageExtent(size -> size.set(width, height, 1)));
				vkCmdPipelineBarrier(commands, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT, 0,
						VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(VK_ACCESS_HOST_READ_BIT), null, null);
			}
		});
		ByteBuffer pixels = MemoryUtil.memByteBuffer(back.address, length);
		boolean blueFirst = colorFormat == VK_FORMAT_B8G8R8A8_UNORM;
		byte[] colors = new byte[width * height * 3];
		for (int from = 0, to = 0; from < length; from += 4, to += 3) {
			colors[to] = pixels.get(from + (blueFirst ? 2 : 0));
			colors[to + 1] = pixels.get(from + 1);
			colors[to + 2] = pixels.get(from + (blueFirst ? 0 : 2));
		}
		free(back);
		return colors;
	}

	private static void barrier(VkCommandBuffer commands, long image, int aspect, int levels, int stageBefore, int stageAfter, int before, int after, int layout, int nextLayout) {
		try (MemoryStack stack = stackPush()) {
			VkImageMemoryBarrier.Buffer about = VkImageMemoryBarrier.calloc(1, stack).sType$Default().image(image).srcAccessMask(before).dstAccessMask(after)
					.oldLayout(layout).newLayout(nextLayout);
			about.subresourceRange().set(aspect, 0, levels, 0, 1);
			vkCmdPipelineBarrier(commands, stageBefore, stageAfter, 0, null, null, about);
		}
	}

	private int depthParts() {
		boolean stencil = depthFormat == VK_FORMAT_D24_UNORM_S8_UINT || depthFormat == VK_FORMAT_D32_SFLOAT_S8_UINT;
		return stencil ? VK_IMAGE_ASPECT_DEPTH_BIT | VK_IMAGE_ASPECT_STENCIL_BIT : VK_IMAGE_ASPECT_DEPTH_BIT;
	}

	/** The driver takes back everything together with the program. It only must not be busy with it. */
	void finish() {
		vkDeviceWaitIdle(device);
	}
}
