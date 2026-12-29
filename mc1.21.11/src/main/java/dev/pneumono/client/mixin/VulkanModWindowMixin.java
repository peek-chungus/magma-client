package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.PneumonoClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Fixes a crash in VulkanMod 0.6.8. While the window changes size there may be no picture to draw the frame on. VulkanMod went on
 * anyway, with a picture number that was never filled in, and then waited for that picture. This frame is now drawn without being
 * shown, as VulkanMod already does while the window is minimized, and the next one starts with new pictures.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.Renderer", remap = false)
abstract class VulkanModWindowMixin {
	@Unique
	private static final int OUT_OF_DATE = -1000001004;
	@Unique
	private static boolean pneumono$noPicture;

	@ModifyExpressionValue(method = "beginFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkAcquireNextImageKHR(Lorg/lwjgl/vulkan/VkDevice;JJJJLjava/nio/IntBuffer;)I"), require = 0)
	private int pneumono$askForPicture(int result) {
		pneumono$noPicture = result == OUT_OF_DATE && !PneumonoClient.BASELINE;
		return result;
	}

	@ModifyExpressionValue(method = "beginFrame", at = @At(value = "INVOKE", target = "Ljava/nio/IntBuffer;get(I)I"), require = 0)
	private int pneumono$pictureNumber(int number) {
		return pneumono$noPicture ? 0 : number;
	}

	@ModifyArg(method = "beginFrame", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/framebuffer/SwapChain;setAcquired(Z)V"), require = 0)
	private boolean pneumono$hasPicture(boolean acquired) {
		return acquired && !pneumono$noPicture;
	}
}
