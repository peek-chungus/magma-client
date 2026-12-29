package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.device.GpuSurface;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuSurface;
import dev.pneumono.client.platform.VulkanScreen;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkQueue;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** How the game shows pictures, unless the player turned on "Prefer DXGI Present". */
@Mixin(VulkanGpuSurface.class)
abstract class VulkanGpuSurfaceMixin {
	@Shadow @Final private VulkanDevice device;
	@Shadow private long swapchain;
	@Shadow private int currentImageIndex;

	@Inject(method = "destroySwapchain", at = @At("HEAD"))
	private void pneumono$gone(CallbackInfo info) {
		VulkanScreen.gone();
	}

	@Inject(method = "configure", at = @At("RETURN"))
	private void pneumono$made(GpuSurface.Configuration config, CallbackInfo info) {
		VulkanScreen.made(device.vkDevice(), swapchain);
	}

	@Inject(method = "acquireNextTexture", at = @At("RETURN"))
	private void pneumono$image(CallbackInfo info) {
		VulkanScreen.image(currentImageIndex);
	}

	@WrapOperation(method = "present", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkQueuePresentKHR(Lorg/lwjgl/vulkan/VkQueue;Lorg/lwjgl/vulkan/VkPresentInfoKHR;)I"))
	private int pneumono$show(VkQueue queue, VkPresentInfoKHR present, Operation<Integer> show) {
		VulkanScreen.beforeShow(present);
		int result = show.call(queue, present);
		VulkanScreen.handedOver(result);
		return result;
	}
}
