package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.InputDelay;
import dev.pneumono.client.vulkan.VulkanPipelines;
import dev.pneumono.client.vulkan.VulkanScreen;
import net.vulkanmod.vulkan.Renderer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkQueue;
import org.lwjgl.vulkan.VkSubmitInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.IntBuffer;

@Mixin(value = Renderer.class, remap = false)
abstract class RendererMixin {
	/** What tells that the newest picture is done. */
	@Unique private long pneumono$newest;

	@Inject(method = "beginFrame", at = @At("RETURN"))
	private void pneumono$newFrame(CallbackInfo info) {
		VulkanPipelines.newFrame();
	}

	@Inject(method = "recreateSwapChain", at = @At("HEAD"))
	private void pneumono$newScreen(CallbackInfo info) {
		VulkanScreen.stop();
	}

	@Inject(method = "cleanUpResources", at = @At("HEAD"))
	private void pneumono$stop(CallbackInfo info) {
		VulkanScreen.stop();
		VulkanPipelines.stop();
	}

	@WrapOperation(method = "beginFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VK10;vkWaitForFences(Lorg/lwjgl/vulkan/VkDevice;JZJ)I"))
	private int pneumono$waitForCard(VkDevice device, long fence, boolean all, long timeout, Operation<Integer> wait) {
		long start = System.nanoTime();
		int result = wait.call(device, fence, all, timeout);
		// VulkanMod has a setting for how many pictures the card may get, and with only one this is the newest
		if (fence == pneumono$newest) InputDelay.waited(start);
		else InputDelay.waitedInLine(start);
		return result;
	}

	@WrapOperation(method = "beginFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkAcquireNextImageKHR(Lorg/lwjgl/vulkan/VkDevice;JJJJLjava/nio/IntBuffer;)I"))
	private int pneumono$waitForImage(VkDevice device, long swapchain, long timeout, long semaphore, long fence, IntBuffer image, Operation<Integer> wait) {
		long start = System.nanoTime();
		int result = wait.call(device, swapchain, timeout, semaphore, fence, image);
		InputDelay.waited(start);
		return result;
	}

	@WrapOperation(method = {"submitFrame", "flushCmds"}, at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VK10;vkResetFences(Lorg/lwjgl/vulkan/VkDevice;J)I"))
	private int pneumono$reuseFence(VkDevice device, long fence, Operation<Integer> reset) {
		VulkanScreen.reuse(fence);
		return reset.call(device, fence);
	}

	@WrapOperation(method = "submitFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VK10;vkQueueSubmit(Lorg/lwjgl/vulkan/VkQueue;Lorg/lwjgl/vulkan/VkSubmitInfo;J)I"))
	private int pneumono$sent(VkQueue queue, VkSubmitInfo work, long fence, Operation<Integer> submit) {
		InputDelay.sent(Renderer.getCurrentImage());
		int result = submit.call(queue, work, fence);
		pneumono$newest = fence;
		if (result == 0) VulkanScreen.sent(queue.getDevice(), fence);
		return result;
	}

	@WrapOperation(method = "submitFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkQueuePresentKHR(Lorg/lwjgl/vulkan/VkQueue;Lorg/lwjgl/vulkan/VkPresentInfoKHR;)I"))
	private int pneumono$show(VkQueue queue, VkPresentInfoKHR present, Operation<Integer> show) {
		VulkanScreen.beforeShow(queue.getDevice(), present);
		long start = System.nanoTime();
		int result = show.call(queue, present);
		InputDelay.waited(start);
		VulkanScreen.handedOver(result);
		InputDelay.handedOver();
		return result;
	}
}
