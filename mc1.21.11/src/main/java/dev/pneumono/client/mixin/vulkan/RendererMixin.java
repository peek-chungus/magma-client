package dev.pneumono.client.mixin.vulkan;

import dev.pneumono.client.vulkan.VulkanPipelines;
import net.vulkanmod.vulkan.Renderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Renderer.class, remap = false)
abstract class RendererMixin {
	@Inject(method = "beginFrame", at = @At("RETURN"))
	private void pneumono$newFrame(CallbackInfo info) {
		VulkanPipelines.newFrame();
	}

	@Inject(method = "cleanUpResources", at = @At("HEAD"))
	private void pneumono$stop(CallbackInfo info) {
		VulkanPipelines.stop();
	}
}
