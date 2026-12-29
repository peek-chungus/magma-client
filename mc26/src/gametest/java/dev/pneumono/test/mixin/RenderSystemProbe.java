package dev.pneumono.test.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.pneumono.test.MouseAge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderSystem.class)
abstract class RenderSystemProbe {
	@Inject(method = "pollEvents", at = @At("RETURN"))
	private static void pneumono$read(CallbackInfo info) {
		MouseAge.onRead();
	}
}
