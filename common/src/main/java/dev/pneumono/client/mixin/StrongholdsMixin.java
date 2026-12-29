package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.pneumono.client.Modules;
import dev.pneumono.client.early.EarlyWorld;
import dev.pneumono.client.early.Strongholds;
import dev.pneumono.core.LaterTasks;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * When a world starts, the game picks 128 places for strongholds, and then looks for a fitting biome around each of them. That
 * keeps every core busy, on some computers for seconds, and the chunks around the player wait in line behind it. But a chunk
 * far away from all of these places can't have a stronghold, wherever they end up. So the search waits until something is close
 * to one or asks where they are, or until the world has been open for a while. They are in the same places either way.
 */
@Mixin(ChunkGeneratorStructureState.class)
abstract class StrongholdsMixin implements Strongholds {
	/** The game looks at most 112 blocks away, which is 7 chunks. */
	@Unique private static final int NEAR = 16;
	/** By then the chunks around the player are usually there. */
	@Unique private static final int LATER_SECONDS = 10;

	@Unique private final Map<ConcentricRingsStructurePlacement, List<ChunkPos>> pneumono$places = new ConcurrentHashMap<>();
	@Unique private LaterTasks pneumono$search;

	@WrapOperation(method = "generateRingPositions", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
	private CompletableFuture<ChunkPos> pneumono$putOff(Supplier<ChunkPos> find, Executor game, Operation<CompletableFuture<ChunkPos>> original,
			@Local(ordinal = 6) int chunkX, @Local(ordinal = 7) int chunkZ, @Share("places") LocalRef<List<ChunkPos>> places) {
		if (!Modules.FAST_WORLD_LOAD.on()) return original.call(find, game);
		if (pneumono$search == null) {
			pneumono$search = new LaterTasks(game);
			CompletableFuture.delayedExecutor(LATER_SECONDS, TimeUnit.SECONDS, game).execute(pneumono$search::start);
		}
		if (places.get() == null) places.set(new ArrayList<>());
		places.get().add(new ChunkPos(chunkX, chunkZ));
		return original.call(EarlyWorld.whileWanted(find, new ChunkPos(chunkX, chunkZ)), pneumono$search);
	}

	@Inject(method = "generateRingPositions", at = @At("RETURN"))
	private void pneumono$rememberPlaces(Holder<StructureSet> set, ConcentricRingsStructurePlacement strongholds, CallbackInfoReturnable<CompletableFuture<List<ChunkPos>>> info,
			@Share("places") LocalRef<List<ChunkPos>> places) {
		if (places.get() != null) pneumono$places.put(strongholds, places.get());
	}

	@Override
	public boolean pneumono$noneNear(ConcentricRingsStructurePlacement strongholds, int chunkX, int chunkZ) {
		List<ChunkPos> places = pneumono$places.get(strongholds);
		return places != null && places.stream().allMatch(place -> place.getChessboardDistance(chunkX, chunkZ) > NEAR);
	}

	@Inject(method = "getRingPositionsFor", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;ensureStructuresGenerated()V", shift = At.Shift.AFTER))
	private void pneumono$needed(CallbackInfoReturnable<List<ChunkPos>> info) {
		if (pneumono$search != null) pneumono$search.needed();
	}
}
