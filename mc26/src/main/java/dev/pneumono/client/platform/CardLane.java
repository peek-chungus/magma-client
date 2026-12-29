package dev.pneumono.client.platform;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanConst;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuSampler;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import com.mojang.renderpearl.backend.vulkan.VulkanUtils;
import com.mojang.renderpearl.util.TextureViewAndSampler;
import dev.pneumono.core.StepOrder;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkBufferViewCreateInfo;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDescriptorBufferInfo;
import org.lwjgl.vulkan.VkDescriptorImageInfo;
import org.lwjgl.vulkan.VkRect2D;
import org.lwjgl.vulkan.VkViewport;
import org.lwjgl.vulkan.VkWriteDescriptorSet;

import java.nio.LongBuffer;
import java.util.Arrays;
import java.util.List;

/** Commands for the graphics card, and what was set in them last, so that nothing is set twice. */
final class CardLane extends StepOrder.Lane {
	final VkCommandBuffer commands;
	/** The pass that started last in here. */
	CardPass pass;

	private VulkanRenderPipeline pipeline, described;
	private Object[] uniforms = {};
	private final long[] corners = new long[CompiledRenderPipeline.CreateInfo.MAX_VERTEX_BUFFERS], cornersAt = new long[corners.length];
	private long indices;
	private int indexType;
	private int viewX, viewY, viewWidth, viewHeight, cutX, cutY, cutWidth, cutHeight;

	CardLane(int group, VkCommandBuffer commands) {
		super(group);
		this.commands = commands;
	}

	/** Sets everything that the next draw of this pass needs. */
	void set(CardPass pass, CardSteps steps) {
		if (pipeline != pass.pipeline) {
			pipeline = pass.pipeline;
			VK12.vkCmdBindPipeline(commands, VK12.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.vkPipeline());
		}
		if (viewWidth != pass.viewWidth || viewHeight != pass.viewHeight || viewX != pass.viewX || viewY != pass.viewY) setView(pass);
		if (cutWidth != pass.cutWidth || cutHeight != pass.cutHeight || cutX != pass.cutX || cutY != pass.cutY) setCut(pass);
		for (int slot = 0; slot < pass.cornerSlots; slot++) {
			GpuBufferSlice slice = pass.corners[slot];
			if (slice == null) continue;
			long buffer = ((VulkanGpuBuffer) slice.buffer()).vkBuffer();
			if (corners[slot] == buffer && cornersAt[slot] == slice.offset()) continue;
			corners[slot] = buffer;
			cornersAt[slot] = slice.offset();
			try (MemoryStack stack = MemoryStack.stackPush()) {
				VK12.vkCmdBindVertexBuffers(commands, slot, stack.longs(buffer), stack.longs(slice.offset()));
			}
		}
		GpuBuffer wanted = pass.indices;
		if (wanted != null) {
			long buffer = ((VulkanGpuBuffer) wanted).vkBuffer();
			if (indices != buffer || indexType != pass.indexType) {
				indices = buffer;
				indexType = pass.indexType;
				VK12.vkCmdBindIndexBuffer(commands, buffer, 0, indexType);
			}
		}
		int count = pipeline.maxUniformBinding() + 1;
		if (described != pipeline || !Arrays.equals(uniforms, 0, count, pass.uniforms, 0, count)) describe(pass, count, steps);
	}

	private void setView(CardPass pass) {
		viewX = pass.viewX;
		viewY = pass.viewY;
		viewWidth = pass.viewWidth;
		viewHeight = pass.viewHeight;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			VK12.vkCmdSetViewport(commands, 0, VkViewport.malloc(1, stack).x(viewX).y(viewY).width(viewWidth).height(viewHeight).minDepth(0).maxDepth(1));
		}
	}

	private void setCut(CardPass pass) {
		cutX = pass.cutX;
		cutY = pass.cutY;
		cutWidth = pass.cutWidth;
		cutHeight = pass.cutHeight;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			VkRect2D.Buffer cut = VkRect2D.malloc(1, stack);
			cut.offset().set(cutX, cutY);
			cut.extent().set(cutWidth, cutHeight);
			VK12.vkCmdSetScissor(commands, 0, cut);
		}
	}

	/** Tells the card which pictures and buffers the shaders read. */
	private void describe(CardPass pass, int count, CardSteps steps) {
		VulkanDevice device = steps.device();
		List<CompiledRenderPipeline.CreateInfo.Uniform> wanted = pipeline.uniforms();
		long set = steps.descriptorSet(pipeline.descriptorSetLayout());
		try (MemoryStack stack = MemoryStack.stackPush()) {
			VkWriteDescriptorSet.Buffer writes = VkWriteDescriptorSet.calloc(wanted.size(), stack);
			for (int i = 0; i < wanted.size(); i++) {
				CompiledRenderPipeline.CreateInfo.Uniform uniform = wanted.get(i);
				Object value = pass.uniforms[uniform.binding()];
				if (value == null) throw new IllegalStateException("Missing uniform binding(" + uniform.binding() + ") should be a " + uniform.type());
				VkWriteDescriptorSet write = writes.get(i).sType$Default().dstSet(set).dstBinding(uniform.binding()).descriptorCount(1);
				switch (uniform.type()) {
					case UNIFORM_BUFFER -> {
						GpuBufferSlice slice = (GpuBufferSlice) value;
						write.descriptorType(VK12.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER);
						write.pBufferInfo(VkDescriptorBufferInfo.malloc(1, stack).buffer(((VulkanGpuBuffer) slice.buffer()).vkBuffer()).offset(slice.offset()).range(slice.length()));
					}
					case TEXEL_BUFFER -> {
						GpuBufferSlice slice = (GpuBufferSlice) value;
						LongBuffer view = stack.mallocLong(1);
						VkBufferViewCreateInfo create = VkBufferViewCreateInfo.calloc(stack).sType$Default()
								.buffer(((VulkanGpuBuffer) slice.buffer()).vkBuffer()).offset(slice.offset()).range(slice.length()).format(VulkanConst.toVk(uniform.gpuFormat()));
						VulkanUtils.crashIfFailure(device, VK12.vkCreateBufferView(device.vkDevice(), create, null, view), "Couldn't create buffer view for texel buffer");
						long made = view.get(0);
						device.createCommandEncoder().queueForDestroy(() -> VK12.vkDestroyBufferView(device.vkDevice(), made, null));
						write.descriptorType(VK12.VK_DESCRIPTOR_TYPE_UNIFORM_TEXEL_BUFFER);
						write.pTexelBufferView(view);
					}
					case COMBINED_IMAGE_SAMPLER -> {
						TextureViewAndSampler both = (TextureViewAndSampler) value;
						write.descriptorType(VK12.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER);
						write.pImageInfo(picture(both.view(), ((VulkanGpuSampler) both.sampler()).vkSampler(), stack));
					}
					case INPUT_ATTACHMENT -> {
						write.descriptorType(VK12.VK_DESCRIPTOR_TYPE_INPUT_ATTACHMENT);
						write.pImageInfo(picture((GpuTextureView) value, 0, stack));
					}
				}
			}
			VK12.vkUpdateDescriptorSets(device.vkDevice(), writes, null);
			VK12.vkCmdBindDescriptorSets(commands, VK12.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.pipelineLayout(), 0, stack.longs(set), null);
		}
		described = pipeline;
		if (uniforms.length < count) uniforms = new Object[count];
		System.arraycopy(pass.uniforms, 0, uniforms, 0, count);
	}

	private static VkDescriptorImageInfo.Buffer picture(GpuTextureView view, long sampler, MemoryStack stack) {
		return VkDescriptorImageInfo.malloc(1, stack).sampler(sampler).imageView(((VulkanGpuTextureView) view).vkImageView()).imageLayout(VK12.VK_IMAGE_LAYOUT_GENERAL);
	}
}
