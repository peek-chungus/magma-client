package dev.pneumono.test.othermod;

import dev.pneumono.test.OtherMod;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelLoadTracker.class)
abstract class LoadDelayProbe {
	@Inject(method = "<init>(J)V", at = @At("TAIL"))
	private void pneumono$delay(long delay, CallbackInfo info) {
		OtherMod.usedDelay = delay;
	}
}
