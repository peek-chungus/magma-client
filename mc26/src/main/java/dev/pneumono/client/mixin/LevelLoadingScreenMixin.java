package dev.pneumono.client.mixin;

import dev.pneumono.client.WorldLoadTimer;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelLoadingScreen.class)
abstract class LevelLoadingScreenMixin {
	@Inject(method = "onClose", at = @At("TAIL"))
	private void pneumono$playable(CallbackInfo info) {
		WorldLoadTimer.playable();
	}
}
