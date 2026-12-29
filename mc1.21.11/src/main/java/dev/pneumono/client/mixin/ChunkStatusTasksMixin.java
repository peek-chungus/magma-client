package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.pneumono.client.Modules;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.util.Util;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * This version of the game has a single thread that covers the ground with grass and sand and digs the caves, chunk by chunk.
 * Minecraft 26.4 does both on the threads that make the ground itself, several chunks at once, and so does this. It cannot change
 * the world: in these two steps a chunk only changes itself, and nothing is left to chance.
 */
@Mixin(ChunkStatusTasks.class)
abstract class ChunkStatusTasksMixin {
	@WrapMethod(method = {"generateSurface", "generateCarvers"})
	private static CompletableFuture<ChunkAccess> pneumono$severalAtOnce(WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> game) {
		// Another mod's way of making the ground may count on having a thread to itself.
		if (!Modules.FAST_WORLD_LOAD.on() || context.generator().getClass() != NoiseBasedChunkGenerator.class) return game.call(context, step, chunks, chunk);
		return CompletableFuture.supplyAsync(() -> game.call(context, step, chunks, chunk), Util.backgroundExecutor()).thenCompose(Function.identity());
	}
}
