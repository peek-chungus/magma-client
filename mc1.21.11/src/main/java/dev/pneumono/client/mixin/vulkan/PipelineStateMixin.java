package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.client.Modules;
import net.vulkanmod.vulkan.shader.PipelineState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * VulkanMod makes a pipeline for every difference in the drawing state, even in settings that do nothing because what they belong
 * to is off. This sets those to zero, so that states that draw the same are the same. The first bits say if each part is on.
 */
@Mixin(value = PipelineState.class, remap = false)
abstract class PipelineStateMixin {
	@ModifyReturnValue(method = "getDepthState", at = @At("RETURN"))
	private static int pneumono$noDepthTest(int state) {
		return (state & 1) == 0 && Modules.FEWER_FREEZES.on() ? 0 : state;
	}

	@ModifyReturnValue(method = "getBlendState", at = @At("RETURN"))
	private static int pneumono$noBlending(int state) {
		return (state & 1 << 24) == 0 && Modules.FEWER_FREEZES.on() ? 0 : state;
	}

	@ModifyReturnValue(method = "getLogicOpState", at = @At("RETURN"))
	private static int pneumono$noLogicOp(int state) {
		return (state & 1) == 0 && Modules.FEWER_FREEZES.on() ? 0 : state;
	}
}
