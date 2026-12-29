package dev.pneumono.client.platform;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanConst;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanUtils;
import com.mojang.renderpearl.frontend.FrontendCommandEncoder;
import com.mojang.renderpearl.util.TextureViewAndSampler;
import dev.pneumono.client.BackFaces;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.mixin.VulkanCommandEncoderAccessor;
import dev.pneumono.core.StepOrder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Vector4fc;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkClearAttachment;
import org.lwjgl.vulkan.VkClearRect;
import org.lwjgl.vulkan.VkClearValue;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkFramebufferCreateInfo;
import org.lwjgl.vulkan.VkRenderPassBeginInfo;
import org.lwjgl.vulkan.VkSubpassBeginInfo;
import org.lwjgl.vulkan.VkSubpassEndInfo;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Minecraft 26.4.1 has the graphics card finish everything after each step of a frame, about 16 times in a normal one. While the last bit of
 * a step gets done, most of the card has nothing to do. This sorts the steps into groups with {@link StepOrder}, so that the card stops
 * three or four times. Every step still finds what it needs, and what is drawn into a picture stays in order, so the picture is the same.
 *
 * <p>Each group has commands of its own, which stay open until the frame is sent. That way a step can still go into an early group when
 * later ones have already begun. Render thread only.
 */
public final class CardSteps implements StepOrder.Card<CardLane> {
	/** What the game writes its commands with, if they can be sorted. */
	public interface Sorted {
		CardSteps pneumono$steps();
	}

	/** Only tests change these. */
	public static boolean enabled = true, direct = true;
	/** How many stops there were so far, and how often drawing into pictures started. Only tests read them. */
	public static int stops, begun;

	final VulkanCommandEncoder encoder;
	private final VulkanCommandEncoderAccessor access;
	private final StepOrder<CardLane> order = new StepOrder<>(this);
	/** Whether there are steps that were not sent yet. */
	private boolean started;
	/** Where the copy that the game is about to write down goes. */
	private CardLane aim;
	private CardPass pass;
	private final List<StepOrder.Trace> needs = new ArrayList<>();
	/** What the game sends to the shaders along with the next draw. */
	private ByteBuffer numbers = MemoryUtil.memAlloc(128);
	/** The buffers that have a {@link Traced.Buffer#pneumono$fresh fresh} copy. */
	private final List<Traced.Buffer> fresh = new ArrayList<>();

	public CardSteps(VulkanCommandEncoder encoder) {
		this.encoder = encoder;
		access = (VulkanCommandEncoderAccessor) encoder;
	}

	/** Shader mods change how the game draws in just the same place, so next to them everything stays as it is. */
	private static boolean on() {
		return enabled && !PneumonoClient.BASELINE && !BackFaces.SHADERS && Modules.FAST_DRAWING.on();
	}

	/** Whether the next step is ours. What was decided stays until the frame is sent. */
	public boolean ours() {
		if (started) return true;
		if (!on()) return false;
		// What the game wrote down itself comes first
		if (access.pneumono$currentCommandBuffer() != null) access.pneumono$endCommandBuffer();
		return started = true;
	}

	VulkanDevice device() {
		return access.pneumono$device();
	}

	long descriptorSet(long layout) {
		return access.pneumono$allocateDescriptorSet(layout);
	}

	void keepNumbers(ByteBuffer value) {
		if (numbers.capacity() < value.remaining()) numbers = MemoryUtil.memRealloc(numbers, value.remaining());
		numbers.clear().limit(value.remaining());
		MemoryUtil.memCopy(value, numbers);
	}

	void sendNumbers(CardPass pass) {
		VK12.vkCmdPushConstants(pass.lane.commands, pass.pipeline.pipelineLayout(), VK12.VK_SHADER_STAGE_ALL, 0, numbers);
	}

	static StepOrder.Target target(GpuTextureView view) {
		return new StepOrder.Target(trace(view.texture()), view.baseMipLevel());
	}

	private static StepOrder.Trace trace(GpuTexture texture) {
		return ((Traced) texture).pneumono$trace();
	}

	/** Null if the card never writes to this buffer. */
	private static StepOrder.Trace trace(GpuBuffer buffer) {
		return (buffer.usage() & GpuBuffer.USAGE_COPY_DST) == 0 ? null : ((Traced) buffer).pneumono$trace();
	}

	/** Whether this is the picture that the world, the hand and the HUD are drawn into. */
	static boolean isMain(GpuTexture texture) {
		GameRenderer renderer = Minecraft.getInstance().gameRenderer;
		return renderer != null && renderer.mainRenderTarget().getColorTexture() == texture;
	}

	// Copies

	/** The game is about to copy from one place to another. */
	private void aim(StepOrder.Trace from, StepOrder.Trace into, int layer, long left, long top, long right, long bottom) {
		int group = order.toWrite(into, layer, left, top, right, bottom);
		if (from != null) group = Math.max(group, order.toRead(from));
		aim = order.outside(group);
		if (from != null) order.read(from, group);
		order.write(into, group, layer, left, top, right, bottom);
	}

	/** @param from null for something that the processor writes before the frame is sent */
	public void intoBuffer(GpuBuffer from, GpuBuffer into, long start, long length) {
		if (!ours()) return;
		((Traced.Buffer) into).pneumono$fresh(null);
		aim(from == null ? null : trace(from), ((Traced) into).pneumono$trace(), 0, start, 0, start + length, 1);
	}

	/**
	 * The game writes a few numbers for the shaders in every frame, such as where the camera looks, and copies them to where the card reads
	 * them. The card can also read them right where they come from, and then no step has to wait for the copy.
	 */
	public boolean direct(GpuBufferSlice into, int length) {
		return started && direct && (into.buffer().usage() & (GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER)) == GpuBuffer.USAGE_UNIFORM && length == into.buffer().size() && length <= 1024;
	}

	/** This is what will be in that buffer after the copy. */
	public void fresh(GpuBuffer into, GpuBufferSlice from) {
		Traced.Buffer buffer = (Traced.Buffer) into;
		buffer.pneumono$fresh(from);
		fresh.add(buffer);
	}

	/** Where to read this best. */
	static GpuBufferSlice source(GpuBufferSlice wanted) {
		GpuBufferSlice fresh = ((Traced.Buffer) wanted.buffer()).pneumono$fresh();
		return fresh == null ? wanted : fresh.slice(wanted.offset(), wanted.length());
	}

	public void intoPicture(GpuBuffer from, GpuTexture into, int level, int layer, int x, int y, int width, int height) {
		if (ours()) aim(from == null ? null : trace(from), trace(into), layer(level, layer), x, y, x + width, y + height);
	}

	public void outOfPicture(GpuTexture from, GpuBuffer into, long start, long length) {
		if (!ours()) return;
		((Traced.Buffer) into).pneumono$fresh(null);
		aim(trace(from), ((Traced) into).pneumono$trace(), 0, start, 0, start + length, 1);
	}

	public void betweenPictures(GpuTexture from, GpuTexture into, int level, int x, int y, int width, int height) {
		if (ours()) aim(trace(from), trace(into), layer(level, 0), x, y, x + width, y + height);
	}

	/** Pictures have few levels, so both numbers fit into one. */
	private static int layer(int level, int layer) {
		return layer * 32 + level;
	}

	/** The copy is written down. */
	public void copied() {
		aim = null;
	}

	/** Where the game writes down a command, or null for its own place. */
	public VkCommandBuffer commands() {
		if (aim != null) return aim.commands;
		if (pass != null) return pass.commands();
		// Something that we don't know, like taking the time. It has to come after everything so far.
		if (started) access.pneumono$endCommandBuffer();
		return null;
	}

	/** Whether the game must not have the card stop after this step. */
	public boolean noStop() {
		return aim != null;
	}

	// Clearing

	/**
	 * Clears a picture as part of the pass that draws into it, if it can. If not, the game does it with a step of its own.
	 *
	 * @param aspect whether it is about colors, depths or stencils, as Vulkan numbers them
	 * @return whether that is done
	 */
	public boolean clear(GpuTexture picture, int aspect, Vector4fc color, float depth, int stencil) {
		if (!ours()) return false;
		StepOrder.Trace trace = trace(picture);
		int levels = picture.getMipLevels();
		CardLane lane = levels == 1 ? order.inside(new StepOrder.Target(trace, 0)) : null;
		if (lane != null) {
			List<RenderPassDescriptor.Attachment> pictures = lane.pass.descriptor.attachments();
			int index = 0;
			while (pictures.get(index).textureView().texture() != picture) index++;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				VkClearAttachment.Buffer clear = VkClearAttachment.calloc(1, stack);
				clear(clear, lane.pass, index, aspect, color, depth, stencil);
				clear(lane, clear, 0, 0, picture.getWidth(0), picture.getHeight(0), stack);
			}
			return true;
		}
		int group = 0;
		for (int level = 0; level < levels; level++) group = Math.max(group, order.toWrite(trace, level, 0, 0, Long.MAX_VALUE, Long.MAX_VALUE));
		aim = order.outside(group);
		for (int level = 0; level < levels; level++) order.write(trace, group, level, 0, 0, Long.MAX_VALUE, Long.MAX_VALUE);
		return false;
	}

	private static void clear(VkClearAttachment.Buffer clear, CardPass pass, int index, int aspect, Vector4fc color, float depth, int stencil) {
		clear.aspectMask(aspect);
		if (aspect == VK12.VK_IMAGE_ASPECT_COLOR_BIT) {
			clear.colorAttachment(pass.descriptor.layout().subpass(0).colorAttachments().indexOf((byte) index));
			VulkanUtils.putRGBA(clear.clearValue().color(), color);
		} else {
			clear.clearValue().depthStencil().depth(depth).stencil(stencil);
		}
	}

	private static void clear(CardLane lane, VkClearAttachment.Buffer clears, int x, int y, int width, int height, MemoryStack stack) {
		VkClearRect.Buffer where = VkClearRect.calloc(1, stack).layerCount(1);
		where.rect().offset().set(x, y);
		where.rect().extent().set(width, height);
		VK12.vkCmdClearAttachments(lane.commands, clears, where);
	}

	/** Clears what a pass wants cleared when it starts, while its pictures are already being drawn into. */
	private static void clear(CardLane lane, CardPass pass) {
		if (!pass.clears()) return;
		List<RenderPassDescriptor.Attachment> pictures = pass.descriptor.attachments();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			VkClearAttachment.Buffer clears = VkClearAttachment.calloc(pictures.size(), stack);
			for (int i = 0; i < pictures.size(); i++) {
				RenderPassDescriptor.Attachment.ClearValue value = pictures.get(i).clearValue();
				if (value == null) continue;
				clear(clears, pass, i, VulkanConst.formatAspectMask(pictures.get(i).textureView().texture().getFormat()), value.color(), value.depth(), value.stencil());
				clears.position(clears.position() + 1);
			}
			RenderPass.RenderArea area = pass.descriptor.renderArea();
			clear(lane, clears.flip(), area.x(), area.y(), area.width(), area.height(), stack);
		}
	}

	// Drawing

	public RenderPassBackend open(RenderPassDescriptor descriptor) {
		GpuTextureView first = descriptor.attachments().getFirst().textureView();
		pass = new CardPass(this, descriptor, first.getWidth(0), first.getHeight(0));
		if (pass.alone) place(pass, null);
		return pass;
	}

	/** Whether the card is still drawing into these colors and depths, so that more can be drawn there without a stop. */
	public static boolean drawing(CommandEncoder encoder, GpuTextureView colors, GpuTextureView depths) {
		if (!(encoder instanceof FrontendCommandEncoder front) || !(front.backend() instanceof Sorted sorted)) return false;
		CardSteps steps = sorted.pneumono$steps();
		CardLane lane = steps.started ? steps.order.inside(target(colors)) : null;
		if (lane == null) return false;
		List<RenderPassDescriptor.Attachment> pictures = lane.pass.descriptor.attachments();
		return pictures.size() == 2 && pictures.getFirst().textureView() == colors && pictures.getLast().textureView() == depths;
	}

	/** Whether the pass that the game has open is ours. */
	public boolean drawing() {
		return pass != null;
	}

	public void close() {
		if (pass.lane == null && pass.clears()) place(pass, null);
		pass = null;
	}

	/** Finds the place for the next draw of a pass. */
	void place(CardPass pass, GpuBuffer draws) {
		needs.clear();
		for (Object value : pass.uniforms) {
			// What is left is one of its own pictures
			if (value instanceof GpuBufferSlice slice) need(slice.buffer());
			else if (value instanceof TextureViewAndSampler picture) needs.add(trace(picture.view().texture()));
		}
		for (int slot = 0; slot < pass.cornerSlots; slot++) {
			if (pass.corners[slot] != null) need(pass.corners[slot].buffer());
		}
		if (pass.indices != null) need(pass.indices);
		if (draws != null) need(draws);

		int group = 0;
		for (int i = 0; i < needs.size(); i++) group = Math.max(group, order.toRead(needs.get(i)));
		CardLane lane = order.place(pass.step, group);
		// Someone else has already started to draw there
		if (pass.lane == null && lane.pass != pass) clear(lane, pass);
		pass.lane = lane;
		for (int i = 0; i < needs.size(); i++) order.read(needs.get(i), lane.group());
	}

	private void need(GpuBuffer buffer) {
		StepOrder.Trace trace = trace(buffer);
		if (trace != null) needs.add(trace);
	}

	@Override
	public CardLane lane(int group) {
		return new CardLane(group, encoder.allocateAndBeginTransientCommandBuffer());
	}

	@Override
	public void begin(CardLane lane, StepOrder.Pass step) {
		CardPass pass = this.pass;
		lane.pass = pass;
		begun++;
		VulkanDevice device = device();
		// Others may go on in here, and then they need all of the pictures, and still need them later
		boolean asWanted = pass.alone || pass.lane == null && pass.whole;
		List<RenderPassDescriptor.Attachment> pictures = pass.descriptor.attachments();
		if (!pass.alone) pictures = pictures.stream().map(picture -> kept(picture, asWanted)).toList();
		GpuTextureView first = pictures.getFirst().textureView();
		int width = first.getWidth(0), height = first.getHeight(0);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			LongBuffer views = stack.mallocLong(pictures.size());
			VkClearValue.Buffer clears = VkClearValue.calloc(pictures.size(), stack);
			for (int i = 0; i < pictures.size(); i++) {
				views.put(i, ((VulkanGpuTextureView) pictures.get(i).textureView()).vkImageView());
				RenderPassDescriptor.Attachment.ClearValue value = pictures.get(i).clearValue();
				if (value == null) continue;
				GpuFormat format = pictures.get(i).textureView().texture().getFormat();
				if (format.hasColorAspect()) VulkanUtils.putRGBA(clears.get(i).color(), value.color());
				else clears.get(i).depthStencil().depth(value.depth()).stencil(value.stencil());
			}
			long renderPass = device.renderpassCache().getRenderPass(pass.descriptor.layout(), pictures);
			VkFramebufferCreateInfo create = VkFramebufferCreateInfo.calloc(stack).sType$Default().renderPass(renderPass).pAttachments(views).width(width).height(height).layers(1);
			LongBuffer made = stack.mallocLong(1);
			VulkanUtils.crashIfFailure(device, VK12.vkCreateFramebuffer(device.vkDevice(), create, null, made), "Failed to create VkFramebuffer");
			long framebuffer = made.get(0);
			encoder.queueForDestroy(() -> VK12.vkDestroyFramebuffer(device.vkDevice(), framebuffer, null));
			VkRenderPassBeginInfo begin = VkRenderPassBeginInfo.calloc(stack).sType$Default().renderPass(renderPass).framebuffer(framebuffer).pClearValues(clears);
			if (pass.alone) {
				RenderPass.RenderArea area = pass.descriptor.renderArea();
				begin.renderArea().offset().set(area.x(), area.y());
				begin.renderArea().extent().set(area.width(), area.height());
			} else {
				begin.renderArea().extent().set(width, height);
			}
			VK12.vkCmdBeginRenderPass2(lane.commands, begin, VkSubpassBeginInfo.calloc(stack).sType$Default().contents(VK12.VK_SUBPASS_CONTENTS_INLINE));
		}
		if (!asWanted && pass.lane == null) clear(lane, pass);
	}

	private static RenderPassDescriptor.Attachment kept(RenderPassDescriptor.Attachment picture, boolean asWanted) {
		if (picture.store() && (asWanted || picture.load() && picture.clearValue() == null)) return picture;
		return new RenderPassDescriptor.Attachment(picture.textureView(), !asWanted || picture.load(), true, asWanted ? picture.clearValue() : null);
	}

	@Override
	public void end(CardLane lane) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			VK12.vkCmdEndRenderPass2(lane.commands, VkSubpassEndInfo.calloc(stack).sType$Default());
		}
	}

	/** Sends all steps so far to the card, in order. */
	public void finish() {
		if (pass != null) throw new IllegalStateException("Cannot end command buffer while inside RenderPass");
		if (!started) return;
		started = false;
		order.finish();
		for (int i = 0; i < fresh.size(); i++) fresh.get(i).pneumono$fresh(null);
		fresh.clear();
	}

	@Override
	public void send(CardLane lane, boolean lastOfGroup) {
		if (lastOfGroup) {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				VulkanCommandEncoder.memoryBarrier(lane.commands, stack);
			}
			stops++;
		}
		VulkanUtils.crashIfFailure(device(), VK12.vkEndCommandBuffer(lane.commands), "Failed to end VkCommandBuffer");
		access.pneumono$submissionBuilder().executeCommands(lane.commands);
	}
}
