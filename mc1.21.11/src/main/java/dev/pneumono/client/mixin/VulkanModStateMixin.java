package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.pneumono.client.PneumonoClient;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fixes a black view in VulkanMod 0.6.8. It sets blending, depth and culling only when the pipeline differs from the last one, but
 * its own terrain drawing changes them without telling. A spectator in lava sees no sky and no HUD, so the darkened screen edges are
 * the last thing drawn in one frame and the first after the terrain in the next. They got the terrain's blending and hid the view.
 * The normal game forgets the last pipeline at the start of every render pass. Never remembering it is simpler.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.engine.VkCommandEncoder", remap = false)
abstract class VulkanModStateMixin {
	@ModifyExpressionValue(method = "applyPipelineState", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
			target = "Lnet/vulkanmod/render/engine/VkCommandEncoder;lastPipeline:Lcom/mojang/blaze3d/pipeline/RenderPipeline;"), require = 0)
	private RenderPipeline pneumono$forgetPipeline(RenderPipeline last) {
		return PneumonoClient.BASELINE ? last : null;
	}
}
