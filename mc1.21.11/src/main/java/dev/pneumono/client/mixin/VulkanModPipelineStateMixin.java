package dev.pneumono.client.mixin;

import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.VulkanModFormats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Objects;

/**
 * Fixes a leak in VulkanMod 0.6.8. It keeps a drawing program for every render pass it was used in. When the window changes size, all
 * render passes are new, so it built every program again and kept the old ones for good: a few megabytes for each step of dragging the
 * window's edge. A program only depends on the picture's formats, so it now fits every render pass with the same ones.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.shader.PipelineState", remap = false)
abstract class VulkanModPipelineStateMixin {
	@Shadow
	int assemblyRasterState;
	@Shadow
	int blendState_i;
	@Shadow
	int depthState_i;
	@Shadow
	int colorMask_i;
	@Shadow
	int logicOp_i;
	/** 0 means unknown, and then VulkanMod compares the render pass itself, as before. */
	@Unique
	private long pneumono$formats;

	@Inject(method = "<init>", at = @At("RETURN"), require = 0)
	private void pneumono$readFormats(int assemblyRasterState, int blendState, int depthState, int logicOp, int colorMask, @Coerce Object renderPass, CallbackInfo info) {
		if (!PneumonoClient.BASELINE) pneumono$formats = VulkanModFormats.of(renderPass);
	}

	@Inject(method = "equals", at = @At("HEAD"), cancellable = true, require = 0)
	private void pneumono$sameFormats(Object o, CallbackInfoReturnable<Boolean> info) {
		if (pneumono$formats == 0 || o == null || o.getClass() != (Object) getClass()) return;
		VulkanModPipelineStateMixin that = (VulkanModPipelineStateMixin) o;
		if (that.pneumono$formats == 0) return;
		info.setReturnValue(pneumono$formats == that.pneumono$formats && assemblyRasterState == that.assemblyRasterState && blendState_i == that.blendState_i
				&& depthState_i == that.depthState_i && colorMask_i == that.colorMask_i && logicOp_i == that.logicOp_i);
	}

	@Inject(method = "hashCode", at = @At("HEAD"), cancellable = true, require = 0)
	private void pneumono$hashFormats(CallbackInfoReturnable<Integer> info) {
		if (pneumono$formats != 0) info.setReturnValue(Objects.hash(blendState_i, depthState_i, logicOp_i, assemblyRasterState, colorMask_i, pneumono$formats));
	}
}
