package dev.pneumono.client.mixin;

import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanQueue;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(VulkanCommandEncoder.class)
public interface VulkanCommandEncoderAccessor {
	@Accessor("device")
	VulkanDevice pneumono$device();

	@Accessor("currentCommandBuffer")
	VkCommandBuffer pneumono$currentCommandBuffer();

	@Accessor("submissionBuilder")
	VulkanQueue.Submission pneumono$submissionBuilder();

	@Invoker("endCommandBuffer")
	void pneumono$endCommandBuffer();

	@Invoker("allocateDescriptorSet")
	long pneumono$allocateDescriptorSet(long layout);
}
