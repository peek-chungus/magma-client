package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerTabOverlay.class)
abstract class PlayerListProbe {
	@Inject(method = "getPlayerInfos", at = @At("HEAD"))
	private void pneumono$count(CallbackInfoReturnable<?> info) {
		Work.playerList++;
	}
}
