package dev.pneumono.client.mixin;

import dev.pneumono.client.early.EarlyWorld;
import dev.pneumono.client.early.Planting;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTaskDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** When a server stops, it finishes, saves and unloads all of its chunks. A world that nobody wants can skip that. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin implements Planting.Has {
	@Shadow @Final private ChunkTaskDispatcher worldgenTaskDispatcher;
	@Unique private Planting pneumono$planting;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void pneumono$prepare(CallbackInfo info) {
		pneumono$planting = new Planting(((ChunkTaskDispatcherAccess) worldgenTaskDispatcher).pneumono$thread()::schedule);
	}

	@Override
	public Planting pneumono$planting() {
		return pneumono$planting;
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void pneumono$stopPlanting(CallbackInfo info) {
		pneumono$planting.close();
	}

	@Inject(method = "hasWork", at = @At("HEAD"), cancellable = true)
	private void pneumono$nothingToFinish(CallbackInfoReturnable<Boolean> info) {
		if (EarlyWorld.discarding()) info.setReturnValue(false);
	}

	@Inject(method = "saveAllChunks", at = @At("HEAD"), cancellable = true)
	private void pneumono$nothingToSave(CallbackInfo info) {
		if (EarlyWorld.discarding()) info.cancel();
	}
}
