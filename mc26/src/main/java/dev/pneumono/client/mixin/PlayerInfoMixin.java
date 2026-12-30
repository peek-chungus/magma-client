package dev.pneumono.client.mixin;

import com.mojang.authlib.GameProfile;
import dev.pneumono.client.hud.TextHuds;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerInfo.class)
abstract class PlayerInfoMixin {
	@Shadow public abstract GameProfile getProfile();

	@Inject(method = "setLatency", at = @At("HEAD"))
	private void pneumono$told(int delay, CallbackInfo info) {
		TextHuds.delayTold(getProfile().id(), delay);
	}
}
