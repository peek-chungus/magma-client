package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import dev.pneumono.client.early.NextPlace;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	/**
	 * A player who changes to another dimension still remembers the block they stood on. In the same tick the game looks at that block
	 * again, now in the new dimension, and waits for a chunk to be loaded or made there. Nobody is anywhere near it.
	 */
	@Inject(method = "setServerLevel", at = @At("TAIL"))
	private void pneumono$forgetBlockBelow(ServerLevel level, CallbackInfo info) {
		if (level.getServer() instanceof IntegratedServer && Modules.FAST_WORLD_LOAD.on()) ((ServerPlayer) (Object) this).mainSupportingBlockPos = Optional.empty();
	}

	@Inject(method = "doTick", at = @At("HEAD"))
	private void pneumono$getSpawnPointReady(CallbackInfo info) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		if (player.isDeadOrDying() && player.level().getServer() instanceof IntegratedServer && Modules.FAST_WORLD_LOAD.on()) NextPlace.dead(player);
	}
}
