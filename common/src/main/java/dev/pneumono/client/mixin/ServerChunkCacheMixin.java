package dev.pneumono.client.mixin;

import dev.pneumono.client.early.EarlyServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow @Final private ServerLevel level;

	/** The server keeps calling this while it waits for a chunk. */
	@Inject(method = "runDistanceManagerUpdates", at = @At("HEAD"))
	private void pneumono$checkpoint(CallbackInfoReturnable<Boolean> info) {
		if (level.getServer() instanceof EarlyServer server) server.checkpoint();
	}
}
