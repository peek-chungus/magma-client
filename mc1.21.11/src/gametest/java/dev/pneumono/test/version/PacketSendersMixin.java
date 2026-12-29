package dev.pneumono.test.version;

import dev.pneumono.test.PacketSenders;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link PacketSenders} about every packet, at the place where the test framework counts it. */
@Mixin(Connection.class)
abstract class PacketSendersMixin {
	@Inject(method = "sendPacket", at = @At("HEAD"))
	private void pneumono$sent(CallbackInfo ci) {
		PacketSenders.sent((Connection) (Object) this);
	}
}
