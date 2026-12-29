package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Modules;
import dev.pneumono.client.early.EarlyWorld;
import dev.pneumono.client.early.Strongholds;
import dev.pneumono.core.LaterTasks;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * When a world starts, the game looks for the places of all its strongholds, 128 of them. That keeps every core busy, on some
 * computers for seconds, and the chunks around the player wait in line behind it. New chunks can't be made without knowing, but
 * the ones of a saved world are already there. So the search waits until something needs it, or until the player has been in the
 * world for a while. The strongholds are in the same places either way.
 */
@Mixin(ChunkGeneratorStructureState.class)
abstract class StrongholdsMixin implements Strongholds {
	/** By then the chunks around the player are usually there. */
	@Unique private static final int LATER_SECONDS = 10;

	@Unique private LaterTasks pneumono$search;

	@WrapOperation(method = "generateRingPositions", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
	private CompletableFuture<ChunkPos> pneumono$putOff(Supplier<ChunkPos> find, Executor game, Operation<CompletableFuture<ChunkPos>> original) {
		if (!Modules.FAST_WORLD_LOAD.on()) return original.call(find, game);
		if (pneumono$search == null) {
			pneumono$search = new LaterTasks(game);
			CompletableFuture.delayedExecutor(LATER_SECONDS, TimeUnit.SECONDS, game).execute(pneumono$search::start);
		}
		return original.call(EarlyWorld.whileWanted(find, new ChunkPos(0, 0)), pneumono$search);
	}

	@Inject(method = "getRingPositionsFor", at = @At("HEAD"))
	private void pneumono$needed(CallbackInfoReturnable<List<ChunkPos>> info) {
		pneumono$findNow();
	}

	@Override
	public void pneumono$findNow() {
		if (pneumono$search != null) pneumono$search.needed();
	}
}
