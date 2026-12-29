package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game wakes its sound thread in every frame to tell it where your ears are. The sound itself is only mixed about a hundred times a second. */
@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
	@Unique private static final long pneumono$PAUSE = 10_000_000;

	@Unique private long pneumono$told;

	@Inject(method = "updateSource", at = @At("HEAD"), cancellable = true)
	private void pneumono$notInEveryFrame(CallbackInfo info) {
		long now = System.nanoTime();
		if (now - pneumono$told < pneumono$PAUSE && Modules.FAST_DRAWING.on()) info.cancel();
		else pneumono$told = now;
	}
}
