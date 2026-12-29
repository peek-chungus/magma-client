package dev.pneumono.test.mixin;

import dev.pneumono.client.platform.ClientScreen;
import dev.pneumono.client.platform.TitleBase;
import dev.pneumono.test.Drawn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The method has another name in each version of the game. */
@Mixin(value = {ClientScreen.class, TitleBase.class}, remap = false)
abstract class ScreenProbe {
	@Inject(method = {"extractRenderState", "render"}, at = @At("HEAD"), require = 1)
	private void pneumono$start(CallbackInfo info) {
		Drawn.start();
	}

	@Inject(method = {"extractRenderState", "render"}, at = @At("RETURN"), require = 1)
	private void pneumono$end(CallbackInfo info) {
		Drawn.endScreen();
	}
}
