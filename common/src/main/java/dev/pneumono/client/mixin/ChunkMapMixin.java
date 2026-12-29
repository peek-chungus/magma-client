package dev.pneumono.client.mixin;

import dev.pneumono.client.early.EarlyWorld;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** When a server stops, it finishes, saves and unloads all of its chunks. A world that nobody wants can skip that. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	@Inject(method = "hasWork", at = @At("HEAD"), cancellable = true)
	private void pneumono$nothingToFinish(CallbackInfoReturnable<Boolean> info) {
		if (EarlyWorld.discarding()) info.setReturnValue(false);
	}

	@Inject(method = "saveAllChunks", at = @At("HEAD"), cancellable = true)
	private void pneumono$nothingToSave(CallbackInfo info) {
		if (EarlyWorld.discarding()) info.cancel();
	}
}
