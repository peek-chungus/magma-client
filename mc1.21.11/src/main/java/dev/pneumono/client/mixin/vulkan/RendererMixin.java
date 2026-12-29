package dev.pneumono.client.mixin.vulkan;

import dev.pneumono.client.vulkan.CornerKernel;
import dev.pneumono.client.vulkan.VulkanPipelines;
import net.vulkanmod.vulkan.Renderer;
import org.lwjgl.PointerBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Renderer.class, remap = false)
abstract class RendererMixin {
	@Inject(method = "beginFrame", at = @At("RETURN"))
	private void pneumono$newFrame(CallbackInfo info) {
		VulkanPipelines.newFrame();
		CornerKernel.newFrame();
	}

	@ModifyArg(method = {"submitFrame", "flushCmds"}, at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VkSubmitInfo;pCommandBuffers(Lorg/lwjgl/PointerBuffer;)Lorg/lwjgl/vulkan/VkSubmitInfo;"))
	private PointerBuffer pneumono$cornersFirst(PointerBuffer commands) {
		return CornerKernel.before(commands);
	}

	@Inject(method = "cleanUpResources", at = @At("HEAD"))
	private void pneumono$stop(CallbackInfo info) {
		VulkanPipelines.stop();
		CornerKernel.stop();
	}
}
