package dev.pneumono.test.mixin;

import dev.pneumono.test.Still;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TextureAtlas.class)
abstract class StillProbe {
	@Inject(method = "cycleAnimationFrames", at = @At("HEAD"), cancellable = true)
	private void pneumono$stay(CallbackInfo info) {
		if (Still.on) info.cancel();
	}
}
