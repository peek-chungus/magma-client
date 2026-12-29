package dev.pneumono.test.server;

import dev.pneumono.test.ServerPackTest;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Writes down what the server hears about its resource packs. */
@Mixin(ServerCommonPacketListenerImpl.class)
abstract class PackAnswerProbe {
	@Inject(method = "handleResourcePackResponse", at = @At("RETURN"))
	private void pneumono$heard(ServerboundResourcePackPacket answer, CallbackInfo info) {
		ServerPackTest.heard(answer.id(), answer.action());
	}
}
