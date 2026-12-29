package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.pneumono.client.early.Planting;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.concurrent.CompletableFuture;

/** The three steps of a chunk that the game's own thread does, and that change or look at blocks which a neighbour may change as well. */
@Mixin(ChunkStatusTasks.class)
abstract class PlantingMixin {
	@WrapMethod(method = "generateFeatures")
	private static CompletableFuture<ChunkAccess> pneumono$plantSeveral(WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> game) {
		return pneumono$planting(context).plant(context.generator(), chunk, () -> game.call(context, step, chunks, chunk));
	}

	@WrapMethod(method = "initializeLight")
	private static CompletableFuture<ChunkAccess> pneumono$lightAfterwards(WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> game) {
		return pneumono$planting(context).look(chunk, false, () -> game.call(context, step, chunks, chunk));
	}

	@WrapMethod(method = "generateSpawn")
	private static CompletableFuture<ChunkAccess> pneumono$animalsAfterwards(WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> game) {
		return pneumono$planting(context).look(chunk, true, () -> game.call(context, step, chunks, chunk));
	}

	@Unique
	private static Planting pneumono$planting(WorldGenContext context) {
		return ((Planting.Has) context.level().getChunkSource().chunkMap).pneumono$planting();
	}
}
