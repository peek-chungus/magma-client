package dev.pneumono.client.platform;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import dev.pneumono.core.StepOrder;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.EXTMultiDraw;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDrawIndexedIndirectCommand;
import org.lwjgl.vulkan.VkDrawIndirectCommand;
import org.lwjgl.vulkan.VkMultiDrawIndexedInfoEXT;
import org.lwjgl.vulkan.VkMultiDrawInfoEXT;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * Takes the place of the game's own class for drawing into pictures. It only starts with the first draw, because only then it is known what
 * the draw needs, and with that the place that {@link CardSteps} can give it.
 */
final class CardPass implements RenderPassBackend {
	final RenderPassDescriptor descriptor;
	final StepOrder.Pass step;
	/** Whether it has several parts. Then it starts at once and the way the game wants it to. */
	final boolean alone;
	/** Whether it may draw everywhere in its pictures. */
	final boolean whole;
	/** Where the last draw went, or null. */
	CardLane lane;

	VulkanRenderPipeline pipeline;
	Object[] uniforms = {};
	final GpuBufferSlice[] corners = new GpuBufferSlice[CompiledRenderPipeline.CreateInfo.MAX_VERTEX_BUFFERS];
	/** How many of the corners are in use at most. */
	int cornerSlots;
	GpuBuffer indices;
	int indexType;
	int viewX, viewY, viewWidth, viewHeight, cutX, cutY, cutWidth, cutHeight;

	private final CardSteps steps;
	/** Whether the next draw reads something else than the last one. */
	private boolean changed = true;
	/** Whether the shaders get numbers along with the draws, and whether those are new. */
	private boolean numbers, newNumbers;
	private int labels;

	CardPass(CardSteps steps, RenderPassDescriptor descriptor, int width, int height) {
		this.steps = steps;
		this.descriptor = descriptor;
		viewWidth = width;
		viewHeight = height;
		RenderPass.RenderArea area = descriptor.renderArea();
		whole = area.x() == 0 && area.y() == 0 && area.width() == width && area.height() == height;
		disableScissor();

		List<RenderPassDescriptor.Attachment> pictures = descriptor.attachments();
		RenderPassLayout.Subpass part = descriptor.layout().subpass(0);
		int used = part.colorAttachments().size() + (part.depthStencilAttachment() == RenderPassLayout.ATTACHMENT_UNUSED ? 0 : 1);
		alone = descriptor.layout().subpasses().size() != 1 || !part.inputAttachments().isEmpty() || used != pictures.size();
		boolean main = false;
		StepOrder.Target[] targets = new StepOrder.Target[pictures.size()];
		for (int i = 0; i < targets.length; i++) {
			targets[i] = CardSteps.target(pictures.get(i).textureView());
			main |= CardSteps.isMain(pictures.get(i).textureView().texture());
		}
		step = new StepOrder.Pass(alone ? StepOrder.Kind.ALONE : main ? StepOrder.Kind.LONG : StepOrder.Kind.SHORT, descriptor.layout(), targets);
	}

	/** Whether it changes its pictures even if it draws nothing. */
	boolean clears() {
		for (RenderPassDescriptor.Attachment picture : descriptor.attachments()) {
			if (picture.clearValue() != null) return true;
		}
		return false;
	}

	private VkCommandBuffer ready(GpuBuffer draws) {
		if (changed || lane == null || draws != null) {
			CardLane before = lane;
			steps.place(this, draws);
			changed = false;
			if (lane != before) newNumbers = numbers;
		}
		lane.set(this, steps);
		if (newNumbers) steps.sendNumbers(this);
		newNumbers = false;
		return lane.commands;
	}

	@Override
	public void nextSubpass() {
		VK12.vkCmdNextSubpass(lane.commands, VK12.VK_SUBPASS_CONTENTS_INLINE);
	}

	/** Names for tools that look at the graphics card. They cost time in every frame, and players don't have such tools. */
	@Override
	public void pushDebugGroup(Supplier<String> label) {
		labels++;
	}

	@Override
	public void popDebugGroup() {
		if (labels-- == 0) throw new IllegalStateException("Can't pop more debug groups than was pushed!");
	}

	@Override
	public void setPipeline(BackendRenderPipeline pipeline) {
		this.pipeline = (VulkanRenderPipeline) pipeline;
		int count = this.pipeline.maxUniformBinding() + 1;
		if (uniforms.length < count) uniforms = new Object[count];
		else Arrays.fill(uniforms, null);
		numbers = newNumbers = false;
	}

	@Override
	public void setUniform(int index, Object value) {
		uniforms[index] = value instanceof GpuBufferSlice slice ? CardSteps.source(slice) : value;
		changed = true;
	}

	@Override
	public void pushConstants(ByteBuffer value) {
		steps.keepNumbers(value);
		numbers = newNumbers = true;
	}

	@Override
	public void setViewport(int x, int y, int width, int height) {
		viewX = x;
		viewY = y;
		viewWidth = width;
		viewHeight = height;
	}

	@Override
	public void enableScissor(int x, int y, int width, int height) {
		cutX = x;
		cutY = y;
		cutWidth = width;
		cutHeight = height;
	}

	@Override
	public void disableScissor() {
		RenderPass.RenderArea area = descriptor.renderArea();
		enableScissor(area.x(), area.y(), area.width(), area.height());
	}

	@Override
	public void setVertexBuffer(int slot, GpuBufferSlice slice) {
		if (slice == null) return;
		corners[slot] = slice;
		cornerSlots = Math.max(cornerSlots, slot + 1);
		changed = true;
	}

	@Override
	public void setIndexBuffer(GpuBuffer buffer, IndexType type) {
		indices = buffer;
		indexType = type == IndexType.SHORT ? VK12.VK_INDEX_TYPE_UINT16 : VK12.VK_INDEX_TYPE_UINT32;
		changed = true;
	}

	@Override
	public void drawIndexed(int count, int instances, int first, int offset, int firstInstance) {
		VK12.vkCmdDrawIndexed(ready(null), count, instances, first, offset, firstInstance);
	}

	@Override
	public void multiDrawIndexed(IntBuffer draws, int instances, int firstInstance, int count) {
		EXTMultiDraw.nvkCmdDrawMultiIndexedEXT(ready(null), count, MemoryUtil.memAddress(draws), instances, firstInstance, VkMultiDrawIndexedInfoEXT.SIZEOF, 0);
	}

	@Override
	public void multiDrawIndexed(PointerBuffer first, IntBuffer counts, IntBuffer offsets, int count) {
		throw new UnsupportedOperationException("Vulkan does not support the multiDrawDirectSeparate device feature");
	}

	@Override
	public void drawIndexedIndirect(GpuBufferSlice draws, int count) {
		VK12.vkCmdDrawIndexedIndirect(ready(draws.buffer()), ((VulkanGpuBuffer) draws.buffer()).vkBuffer(), draws.offset(), count, VkDrawIndexedIndirectCommand.SIZEOF);
	}

	@Override
	public void draw(int count, int instances, int first, int firstInstance) {
		VK12.vkCmdDraw(ready(null), count, instances, first, firstInstance);
	}

	@Override
	public void multiDraw(IntBuffer draws, int instances, int firstInstance, int count) {
		EXTMultiDraw.nvkCmdDrawMultiEXT(ready(null), count, MemoryUtil.memAddress(draws), instances, firstInstance, VkMultiDrawInfoEXT.SIZEOF);
	}

	@Override
	public void multiDraw(IntBuffer first, IntBuffer counts, int count) {
		throw new UnsupportedOperationException("Vulkan does not support the multiDrawDirectSeparate device feature");
	}

	@Override
	public void drawIndirect(GpuBufferSlice draws, int count) {
		VK12.vkCmdDrawIndirect(ready(draws.buffer()), ((VulkanGpuBuffer) draws.buffer()).vkBuffer(), draws.offset(), count, VkDrawIndirectCommand.SIZEOF);
	}

	@Override
	public void writeTimestamp(GpuQueryPool pool, int index) {
		// It asks where to write this down, and gets to commands() below
		steps.encoder.writeTimestamp(pool, index);
	}

	VkCommandBuffer commands() {
		if (lane == null) steps.place(this, null);
		return lane.commands;
	}
}
