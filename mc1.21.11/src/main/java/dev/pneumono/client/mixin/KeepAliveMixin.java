package dev.pneumono.client.mixin;

import dev.pneumono.client.hud.TextHuds;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts how often the server has measured the delay. The answer stays the game's own. Runs on the network thread. */
@Mixin(ClientCommonPacketListenerImpl.class)
abstract class KeepAliveMixin {
	@Inject(method = "handleKeepAlive", at = @At("TAIL"))
	private void pneumono$answered(ClientboundKeepAlivePacket packet, CallbackInfo info) {
		TextHuds.PING.answered(System.nanoTime());
	}
}
