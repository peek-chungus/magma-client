package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.PneumonoClient;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fixes a crash with sharp texture packs (64x and up) in VulkanMod 0.6.8. When the textures fill its upload buffer of 64 MB, it sends
 * what it has so far and starts a new list of commands in the middle of the frame. No pipeline is chosen in a new list, but it went on
 * believing that the last one was. So every texture sheet that came after that was drawn without one.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.Renderer", remap = false)
abstract class VulkanModFlushMixin {
	@Unique
	private boolean pneumono$newList;

	@Inject(method = "beginMainRenderPass", at = @At("HEAD"), require = 0)
	private void pneumono$begin(CallbackInfo info) {
		pneumono$newList = !PneumonoClient.BASELINE;
	}

	@ModifyExpressionValue(method = "bindGraphicsPipeline", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
			target = "Lnet/vulkanmod/vulkan/Renderer;boundPipelineHandle:J"), require = 0)
	private long pneumono$forgetPipeline(long handle) {
		if (!pneumono$newList) return handle;
		pneumono$newList = false;
		return 0;
	}
}
