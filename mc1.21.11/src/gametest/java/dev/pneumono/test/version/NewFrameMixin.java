package dev.pneumono.test.version;

import dev.pneumono.test.Frames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** For {@link DrawListsMixin}. */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.Renderer", remap = false)
abstract class NewFrameMixin {
	@Inject(method = "beginFrame", at = @At("RETURN"))
	private void pneumono$begin(CallbackInfo info) {
		Frames.isNew = true;
	}
}
