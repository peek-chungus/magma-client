package langtest.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import langtest.Meter;
import net.vulkanmod.vulkan.Renderer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkQueue;
import org.lwjgl.vulkan.VkSubmitInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.IntBuffer;

/** How long the main thread is in the four calls that can wait for the card or are mostly the driver's work. */
@Mixin(value = Renderer.class, remap = false)
abstract class RendererMixin {
	@WrapOperation(method = "beginFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VK10;vkWaitForFences(Lorg/lwjgl/vulkan/VkDevice;JZJ)I"))
	private int langtest$wait(VkDevice device, long fence, boolean all, long timeout, Operation<Integer> normal) {
		long since = System.nanoTime();
		int result = normal.call(device, fence, all, timeout);
		Meter.add(Meter.WAIT, since);
		return result;
	}

	@WrapOperation(method = "beginFrame", at = @At(value = "INVOKE",
			target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkAcquireNextImageKHR(Lorg/lwjgl/vulkan/VkDevice;JJJJLjava/nio/IntBuffer;)I"))
	private int langtest$picture(VkDevice device, long swapchain, long timeout, long semaphore, long fence, IntBuffer index, Operation<Integer> normal) {
		long since = System.nanoTime();
		int result = normal.call(device, swapchain, timeout, semaphore, fence, index);
		Meter.add(Meter.ACQUIRE, since);
		return result;
	}

	@WrapOperation(method = "submitFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VK10;vkQueueSubmit(Lorg/lwjgl/vulkan/VkQueue;Lorg/lwjgl/vulkan/VkSubmitInfo;J)I"))
	private int langtest$submit(VkQueue queue, VkSubmitInfo submit, long fence, Operation<Integer> normal) {
		long since = System.nanoTime();
		int result = normal.call(queue, submit, fence);
		Meter.add(Meter.SUBMIT, since);
		return result;
	}

	@WrapOperation(method = "submitFrame", at = @At(value = "INVOKE",
			target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkQueuePresentKHR(Lorg/lwjgl/vulkan/VkQueue;Lorg/lwjgl/vulkan/VkPresentInfoKHR;)I"))
	private int langtest$present(VkQueue queue, VkPresentInfoKHR present, Operation<Integer> normal) {
		long since = System.nanoTime();
		int result = normal.call(queue, present);
		Meter.add(Meter.PRESENT, since);
		return result;
	}
}
