package dev.pneumono.test.mixin;

import dev.pneumono.client.hud.HudRenderer;
import dev.pneumono.test.Drawn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = HudRenderer.class, remap = false)
abstract class HudProbe {
	@Inject(method = "draw", at = @At("HEAD"))
	private static void pneumono$start(CallbackInfo info) {
		Drawn.start();
	}

	@Inject(method = "draw", at = @At("RETURN"))
	private static void pneumono$end(CallbackInfo info) {
		Drawn.endHud();
	}
}
