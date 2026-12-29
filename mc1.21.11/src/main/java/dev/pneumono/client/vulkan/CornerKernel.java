package dev.pneumono.client.vulkan;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.pneumono.client.BackFaces;
import dev.pneumono.client.BackgroundJobs;
import dev.pneumono.client.CardCorners;
import dev.pneumono.client.Corners;
import dev.pneumono.client.Frames;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.mixin.vulkan.MeshDataAccessor;
import dev.pneumono.client.start.CompiledShaders;
import net.vulkanmod.vulkan.Drawer;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import net.vulkanmod.vulkan.memory.MemoryManager;
import net.vulkanmod.vulkan.memory.MemoryType;
import net.vulkanmod.vulkan.memory.MemoryTypes;
import net.vulkanmod.vulkan.memory.buffer.Buffer;
import net.vulkanmod.vulkan.memory.buffer.index.AutoIndexBuffer;
import net.vulkanmod.vulkan.queue.Queue;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import org.joml.Matrix4f;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo;
import org.lwjgl.vulkan.VkCommandBufferBeginInfo;
import org.lwjgl.vulkan.VkComputePipelineCreateInfo;
import org.lwjgl.vulkan.VkDescriptorBufferInfo;
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo;
import org.lwjgl.vulkan.VkDescriptorPoolSize;
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo;
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding;
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkMemoryBarrier;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPushConstantRange;
import org.lwjgl.vulkan.VkQueueFamilyProperties;
import org.lwjgl.vulkan.VkShaderModuleCreateInfo;
import org.lwjgl.vulkan.VkWriteDescriptorSet;

import java.io.IOException;
import java.io.InputStream;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.lwjgl.vulkan.VK10.*;

/**
 * Has the graphics card work out the corners of mobs, chests and items, see {@link CardCorners}. A program that does this kind of work
 * on a card is called a kernel. It runs right before the card draws a frame, and its corners stay in the card's own memory. Normally the
 * card has to fetch them from the computer's memory. It is only used while there are many of them, because it also has a cost of its own.
 * Before that, it has to show on this very card that every bit is the same as from the processor.
 */
public final class CornerKernel {
	/** What a buffer hands out. It remembers which corners are missing in there. */
	public interface Result extends CardCorners.Holder {
		CardCorners.Mesh pneumono$onCard();

		void pneumono$onCard(CardCorners.Mesh mesh);
	}

	private enum State { NOTHING, MAKING, MADE, PROVING, READY, BROKEN }

	/** Memory for the graphics card. */
	private static final class Memory extends Buffer {
		/** In the card, but the processor can write to it. */
		private final boolean near;

		private Memory(String name, int usage, MemoryType type) {
			super(name, usage, type);
			near = false;
		}

		private Memory(String name, int usage) {
			super(name, usage, MemoryTypes.GPU_MEM);
			near = true;
		}

		@Override
		public void createBuffer(long bytes) {
			if (!near) {
				super.createBuffer(bytes);
				return;
			}
			MemoryManager.getInstance().createBuffer(this, bytes, VK_BUFFER_USAGE_TRANSFER_SRC_BIT | usage, NEAR_MEMORY);
			PointerBuffer address = MemoryManager.getInstance().Map(allocation);
			dataPtr = address.get(0);
			MemoryUtil.memFree(address);
		}

		/** Makes it bigger if it has to be. What was in there is lost then. */
		private void need(long bytes) {
			if (bytes <= bufferSize) return;
			if (id != 0) scheduleFree();
			createBuffer(Math.max(bytes, bufferSize * 2));
		}

		private Memory at(long offset) {
			this.offset = offset;
			return this;
		}

		private void free() {
			if (id != 0) MemoryManager.freeBuffer(id, allocation);
			id = 0;
			bufferSize = 0;
		}
	}

	/** VulkanMod prepares the next frame while the card still draws the last one, so each of them needs its own. */
	private static final class Frame {
		private final VkCommandBuffer commands;
		private final long pool, set;
		private final Memory lists = new Memory("corner lists", VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, MemoryTypes.HOST_MEM);
		private final Memory nearLists = new Memory("near corner lists", VK_BUFFER_USAGE_STORAGE_BUFFER_BIT);
		private final Memory copiedLists = new Memory("copied corner lists", VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, MemoryTypes.GPU_MEM);
		private final Memory corners = new Memory("corners", VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_VERTEX_BUFFER_BIT, MemoryTypes.GPU_MEM);
		/** What the set was made for. */
		private final long[] known = new long[3];
		/** How many bytes of corners are taken, and how many more would have been needed. */
		private long used, missing;
		/** Whether some of them are drawn but not worked out yet. */
		private boolean waiting;
		/** Only while the kernel is being tried: whether that is so for this frame, what the processor worked out, how much, and what the card did. */
		private boolean checking;
		private long expected, expectedBytes;
		private Memory got;

		private Frame() {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer handle = stack.mallocPointer(1);
				check(vkAllocateCommandBuffers(device(), VkCommandBufferAllocateInfo.calloc(stack).sType$Default().commandPool(Vulkan.getCommandPool())
						.level(VK_COMMAND_BUFFER_LEVEL_PRIMARY).commandBufferCount(1), handle));
				commands = new VkCommandBuffer(handle.get(0), device());
				LongBuffer made = stack.mallocLong(1);
				check(vkCreateDescriptorPool(device(), VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(1)
						.pPoolSizes(VkDescriptorPoolSize.calloc(1, stack).type(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(3)), null, made));
				pool = made.get(0);
				check(vkAllocateDescriptorSets(device(), VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool).pSetLayouts(stack.longs(bindings)), made));
				set = made.get(0);
			}
			corners.need(1 << 23);
		}

		private void free() {
			vkDestroyDescriptorPool(device(), pool, null);
			lists.free();
			nearLists.free();
			copiedLists.free();
			corners.free();
			if (got != null) got.free();
		}
	}

	/** With fewer faces than the first number it stops, and with more than the second one it starts. */
	private static final int FEW = 1000, MANY = 2000;
	/** Every card can handle this many bytes at once. */
	private static final long MOST = 1 << 27;
	/** How many faces to add when the kernel is tried. */
	private static final int TRIED = 512;
	/** Memory in the card that the processor can write to, and the card sees that right away. */
	private static final int NEAR_MEMORY = VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT | VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;

	/** Where the card reads the lists of a frame. */
	public enum Way { NEAR, COPIED, FAR }

	/** For the test on a PC. */
	public static Way way = Way.NEAR;

	/** For tests: to use the kernel for every single face, or never. */
	public static Boolean always;
	/** For tests: to have every frame checked by the processor. */
	public static boolean checkAll;
	/** How many batches the card has worked out so far, and how many bytes were checked. Only tests read them. */
	public static int drawn;
	public static long checked;

	private static final BackgroundJobs JOBS = new BackgroundJobs("kernels");
	private static volatile State state = State.NOTHING;
	private static long bindings, layout, pipeline;
	private static boolean nearMemory;
	/** All faces that were ever in view, in the card's memory. */
	private static Memory table;
	/** How many of them are there, and since when their numbers are the same. */
	private static int there, age;
	private static Frame[] frames = new Frame[0];
	private static Frame frame;
	private static CardCorners.Mesh drawing;

	private CornerKernel() {}

	public static boolean ready() {
		return state == State.READY;
	}

	/** Called before anything is drawn. The card is done with the last frame that had the same number. */
	public static void newFrame() {
		boolean wanted = Modules.FAST_DRAWING.on() && !BackFaces.SHADERS && state != State.BROKEN;
		if (state == State.NOTHING && wanted && Frames.calm()) {
			state = State.MAKING;
			JOBS.add(List.of(CornerKernel::make));
		}
		drawing = null;
		if (state == State.MADE || state == State.PROVING || state == State.READY) {
			int number = Renderer.getCurrentFrame();
			if (number >= frames.length) frames = Arrays.copyOf(frames, number + 1);
			if (frames[number] == null) frames[number] = new Frame();
			frame = frames[number];
			if (frame.expected != 0) compare();
			frame.checking = checkAll;
			if (frame.missing > 0) frame.corners.need(Math.min(frame.used + frame.missing, MOST));
			frame.used = frame.missing = 0;
			frame.waiting = false;
		}
		boolean on = state == State.READY && wanted && (always != null ? always : CardCorners.seen >= (CardCorners.on ? FEW : MANY));
		CardCorners.newFrame(on);
		if (state == State.MADE) prove();
	}

	/** Called when the game is about to draw something. */
	public static void start(MeshData mesh) {
		drawing = null;
		CardCorners.Mesh faces = ((Result) ((MeshDataAccessor) mesh).pneumono$corners()).pneumono$onCard();
		if (faces == null || faces.faces() * 4 != mesh.drawState().vertexCount()) return;
		long bytes = 4L * faces.faces() * faces.size();
		if (frame.used + bytes <= frame.corners.getBufferSize()) drawing = faces;
		else frame.missing += bytes;
	}

	/** Whether the card draws these right now, so that nobody else needs their corners. */
	public static boolean draws(CardCorners.Mesh mesh) {
		return drawing == mesh;
	}

	/** Draws what was started. False if VulkanMod has to do that. */
	public static boolean draw(Drawer drawer, VertexFormat.Mode mode) {
		if (drawing == null) return false;
		int corners = drawing.faces() * 4;
		take(drawing);
		AutoIndexBuffer order = drawer.getAutoIndexBuffer(mode, corners);
		order.checkCapacity(corners);
		drawer.drawIndexed(frame.corners.at(drawing.to()), order.getIndexBuffer(), order.getIndexCount(corners));
		drawing = null;
		drawn++;
		return true;
	}

	private static void take(CardCorners.Mesh mesh) {
		mesh.to(frame.used);
		frame.used += 4L * mesh.faces() * mesh.size();
		frame.waiting = true;
	}

	/** Called when VulkanMod hands these commands to the card. If there are corners to work out, that has to come first. */
	public static PointerBuffer before(PointerBuffer commands) {
		if (frame == null || !frame.waiting) return commands;
		MemoryStack stack = MemoryStack.stackGet();
		if (frame.checking) expect();
		record(stack);
		frame.waiting = false;
		for (int i = 0; i < CardCorners.meshes(); i++) CardCorners.mesh(i).to(-1);
		PointerBuffer all = stack.mallocPointer(commands.remaining() + 1).put(0, frame.commands);
		for (int i = 0; i < commands.remaining(); i++) all.put(i + 1, commands.get(commands.position() + i));
		return all;
	}

	private static void record(MemoryStack stack) {
		CardCorners.Memory faces = CardCorners.faces(), parts = CardCorners.parts(), shown = CardCorners.shown();
		long before = table.getId();
		table.need((long) faces.room() * CardCorners.FACE);
		if (table.getId() != before || age != CardCorners.age()) there = 0;
		age = CardCorners.age();
		int meshes = CardCorners.meshes();
		long partsAt = meshes * 8L, shownAt = partsAt + (long) parts.count() * CardCorners.PART, facesAt = shownAt + (long) shown.count() * CardCorners.SHOWN;
		long newFaces = (long) (faces.count() - there) * CardCorners.FACE;
		Memory lists = way == Way.NEAR && nearMemory ? frame.nearLists : frame.lists, read = way == Way.COPIED ? frame.copiedLists : lists;
		lists.need(Math.max(facesAt + newFaces, 1 << 20));
		read.need(Math.max(facesAt, 1 << 20));
		long to = lists.getDataPtr();
		for (int i = 0; i < meshes; i++) {
			CardCorners.Mesh mesh = CardCorners.mesh(i);
			MemoryUtil.memPutLong(to + i * 8L, mesh.to() < 0 ? 0 : Corners.two((int) (mesh.to() / 4), mesh.size() / 4));
		}
		MemoryUtil.memCopy(parts.at(0), to + partsAt, shownAt - partsAt);
		MemoryUtil.memCopy(shown.at(0), to + shownAt, facesAt - shownAt);
		if (newFaces > 0) MemoryUtil.memCopy(faces.at(there), to + facesAt, newFaces);
		bind(stack, read);

		VkCommandBuffer commands = frame.commands;
		check(vkBeginCommandBuffer(commands, VkCommandBufferBeginInfo.calloc(stack).sType$Default().flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)));
		if (newFaces > 0) {
			// The last frame may still read the table. If it starts afresh, that has to be over.
			barrier(stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, VK_PIPELINE_STAGE_TRANSFER_BIT, 0);
			copy(stack, lists, facesAt, table, (long) there * CardCorners.FACE, newFaces);
			there = faces.count();
		}
		if (read != lists) copy(stack, lists, 0, read, 0, facesAt);
		if (newFaces > 0 || read != lists) barrier(stack, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
		vkCmdBindPipeline(commands, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
		vkCmdBindDescriptorSets(commands, VK_PIPELINE_BIND_POINT_COMPUTE, layout, 0, stack.longs(frame.set), null);
		vkCmdPushConstants(commands, layout, VK_SHADER_STAGE_COMPUTE_BIT, 0, stack.ints((int) (partsAt / 4), (int) (shownAt / 4), shown.count()));
		vkCmdDispatch(commands, (shown.count() + 7) / 8, 1, 1); // 64 calls each, and there are eight for each entry
		barrier(stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_VERTEX_INPUT_BIT, VK_ACCESS_VERTEX_ATTRIBUTE_READ_BIT);
		if (frame.checking) {
			barrier(stack, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_ACCESS_SHADER_WRITE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_READ_BIT);
			copy(stack, frame.corners, 0, frame.got, 0, frame.used);
			barrier(stack, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_HOST_BIT, VK_ACCESS_HOST_READ_BIT);
		}
		check(vkEndCommandBuffer(commands));
	}

	/** Tells the card which memory to use. The last frame with this number is done, so nothing uses the set right now. */
	private static void bind(MemoryStack stack, Memory lists) {
		Memory[] all = {table, lists, frame.corners};
		for (int i = 0; i < all.length; i++) {
			if (frame.known[i] == all[i].getId()) continue;
			frame.known[i] = all[i].getId();
			vkUpdateDescriptorSets(device(), VkWriteDescriptorSet.calloc(1, stack).sType$Default().dstSet(frame.set).dstBinding(i).descriptorCount(1)
					.descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
					.pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(all[i].getId()).range(VK_WHOLE_SIZE)), null);
		}
	}

	private static void barrier(MemoryStack stack, int after, int written, int before, int read) {
		vkCmdPipelineBarrier(frame.commands, after, before, 0, VkMemoryBarrier.calloc(1, stack).sType$Default().srcAccessMask(written).dstAccessMask(read), null, null);
	}

	private static void copy(MemoryStack stack, Memory from, long fromAt, Memory to, long toAt, long bytes) {
		vkCmdCopyBuffer(frame.commands, from.getId(), to.getId(), VkBufferCopy.calloc(1, stack).srcOffset(fromAt).dstOffset(toAt).size(bytes));
	}

	/** Has the card work out made-up faces of all kinds along with this frame. */
	private static void prove() {
		Random random = new Random(7);
		int first = CardCorners.faces(TRIED + 8);
		for (int i = 0; i < TRIED + 8; i++) {
			for (int corner = 0; corner < 4; corner++) {
				CardCorners.corner(first + i, corner, random.nextInt(-32, 33) / 16f, random.nextFloat() * 3 - 1, (float) random.nextGaussian(), Corners.two(random.nextFloat(), random.nextInt(17) / 16f));
			}
			int side = random.nextInt(7), other = random.nextInt(7);
			CardCorners.look(first + i, side < 6 ? side : CardCorners.TURNED, other < 6 ? other : CardCorners.TURNED, random.nextBoolean() ? 0 : random.nextInt(16));
		}
		CardCorners.Mesh[] meshes = {CardCorners.mesh(null, Corners.WHOLE), CardCorners.mesh(null, Corners.GLINT), CardCorners.mesh(null, Corners.WHOLE)};
		float[] numbers = new float[16];
		int[] looks = new int[6];
		for (int i = 0; i < TRIED; i++) {
			// Turned, moved and stretched in the ways that happen in a world, with numbers that use all of their digits
			for (int n = 0; n < 12; n++) numbers[n] = (float) random.nextGaussian();
			for (int n = 12; n < 15; n++) numbers[n] = (float) random.nextGaussian() * 40;
			for (int n = 0; n < 6; n++) looks[n] = random.nextInt() & 0xffffff;
			int kind = random.nextInt(4), part = CardCorners.part(new Matrix4f().set(numbers), looks, random.nextInt(), random.nextInt(), random.nextInt() & 0xf000f0, kind);
			if ((kind & CardCorners.SPRITE) != 0) CardCorners.sprite(part, random.nextFloat(), random.nextFloat() / 16, random.nextFloat(), random.nextFloat() / 16);
			meshes[random.nextInt(meshes.length)].add(first + i, 1 + random.nextInt(255), part, random.nextInt() & 0xffffff);
		}
		for (CardCorners.Mesh mesh : meshes) take(mesh);
		meshes[2].to(-1); // Nothing may be written for one that isn't drawn
		frame.used -= 4L * meshes[2].faces() * Corners.WHOLE;
		frame.checking = true;
		state = State.PROVING;
	}

	/** Works out what the card has to come to. If VulkanMod already handed over a part of this frame, that is in there. */
	private static void expect() {
		frame.expected = MemoryUtil.nmemReallocChecked(frame.expected, frame.expectedBytes = frame.used);
		for (int i = 0; i < CardCorners.meshes(); i++) {
			CardCorners.Mesh mesh = CardCorners.mesh(i);
			if (mesh.to() >= 0) mesh.write(frame.expected + mesh.to());
		}
		if (frame.got == null) frame.got = new Memory("checked corners", 0, MemoryTypes.HOST_MEM);
		frame.got.need(frame.used);
	}

	private static void compare() {
		long bytes = frame.expectedBytes, got = frame.got.getDataPtr();
		long same = 0;
		while (same < bytes && MemoryUtil.memGetInt(frame.expected + same) == MemoryUtil.memGetInt(got + same)) same += 4;
		checked += same;
		if (same == bytes) {
			if (state == State.PROVING) PneumonoClient.LOGGER.info("The graphics card works out corners just like the processor, tried with {} bytes", bytes);
			state = State.READY;
		} else {
			state = State.BROKEN;
			PneumonoClient.LOGGER.warn("The graphics card gets other corners than the processor, so the processor keeps doing it: {} instead of {} at {} of {}",
					Integer.toHexString(MemoryUtil.memGetInt(got + same)), Integer.toHexString(MemoryUtil.memGetInt(frame.expected + same)), same, bytes);
		}
		MemoryUtil.nmemFree(frame.expected);
		frame.expected = 0;
		if (!checkAll) {
			frame.got.scheduleFree();
			frame.got = null;
		}
	}

	/** Not on the render thread. */
	private static void make() {
		try (MemoryStack stack = MemoryStack.stackPush(); InputStream in = CornerKernel.class.getResourceAsStream("/pneumono/corners.comp")) {
			if (!possible(stack)) {
				state = State.BROKEN;
				return;
			}
			String source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			SPIRVUtils.SPIRV program = (SPIRVUtils.SPIRV) CompiledShaders.get("pneumono corners", source, SPIRVUtils.ShaderKind.COMPUTE_SHADER,
					() -> SPIRVUtils.compileShader("pneumono corners", source, SPIRVUtils.ShaderKind.COMPUTE_SHADER));
			LongBuffer made = stack.mallocLong(1);
			VkDescriptorSetLayoutBinding.Buffer memory = VkDescriptorSetLayoutBinding.calloc(3, stack);
			for (int i = 0; i < 3; i++) memory.get(i).binding(i).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
			check(vkCreateDescriptorSetLayout(device(), VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(memory), null, made));
			bindings = made.get(0);
			check(vkCreatePipelineLayout(device(), VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pSetLayouts(stack.longs(bindings))
					.pPushConstantRanges(VkPushConstantRange.calloc(1, stack).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).size(12)), null, made));
			layout = made.get(0);
			check(vkCreateShaderModule(device(), VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(program.bytecode()), null, made));
			long module = made.get(0);
			VkComputePipelineCreateInfo.Buffer info = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(layout);
			info.stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
			check(vkCreateComputePipelines(device(), VK_NULL_HANDLE, info, null, made));
			pipeline = made.get(0);
			vkDestroyShaderModule(device(), module, null);
			nearMemory = nearMemory();
			table = new Memory("faces", VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, MemoryTypes.GPU_MEM);
			state = State.MADE;
		} catch (IOException | RuntimeException | LinkageError e) {
			state = State.BROKEN;
			PneumonoClient.LOGGER.warn("Could not make the kernel for corners, so the processor keeps doing it", e);
		}
	}

	/** Whether there is memory in the card that the processor can write to. */
	private static boolean nearMemory() {
		for (int i = 0; i < DeviceManager.memoryProperties.memoryTypeCount(); i++) {
			if ((DeviceManager.memoryProperties.memoryTypes(i).propertyFlags() & NEAR_MEMORY) == NEAR_MEMORY) return true;
		}
		return false;
	}

	/** Whether the part of the card that draws can also run kernels. Nearly every card can. */
	private static boolean possible(MemoryStack stack) {
		IntBuffer count = stack.mallocInt(1);
		vkGetPhysicalDeviceQueueFamilyProperties(device().getPhysicalDevice(), count, null);
		VkQueueFamilyProperties.Buffer families = VkQueueFamilyProperties.malloc(count.get(0), stack);
		vkGetPhysicalDeviceQueueFamilyProperties(device().getPhysicalDevice(), count, families);
		return (families.get(Queue.getQueueFamilies().graphicsFamily).queueFlags() & VK_QUEUE_COMPUTE_BIT) != 0;
	}

	/** The graphics card is about to be let go. */
	public static void stop() {
		JOBS.stop();
		state = State.BROKEN;
		CardCorners.on = false;
		for (Frame frame : frames) if (frame != null) frame.free();
		frames = new Frame[0];
		frame = null;
		if (table != null) table.free();
		if (pipeline != 0) vkDestroyPipeline(device(), pipeline, null);
		if (layout != 0) vkDestroyPipelineLayout(device(), layout, null);
		if (bindings != 0) vkDestroyDescriptorSetLayout(device(), bindings, null);
	}

	private static VkDevice device() {
		return Vulkan.getVkDevice();
	}

	private static void check(int result) {
		Vulkan.checkResult(result, "The kernel for corners failed");
	}
}
