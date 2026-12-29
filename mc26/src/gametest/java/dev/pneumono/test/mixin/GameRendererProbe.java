package dev.pneumono.test.mixin;

import dev.pneumono.test.Events;
import dev.pneumono.test.MouseAge;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererProbe {
	@Inject(method = "update", at = @At("HEAD"))
	private void pneumono$draw(CallbackInfo info) {
		MouseAge.onDraw();
		Events.drawing();
	}
}
