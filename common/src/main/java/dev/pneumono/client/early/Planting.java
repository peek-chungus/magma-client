package dev.pneumono.client.early;

import dev.pneumono.client.Modules;
import dev.pneumono.core.AreaQueue;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Trees, plants and ores grow over the edges of their chunk. That is why the game places them with a single thread, one chunk after
 * the other, and on a computer with many cores all other threads end up waiting for it. But two chunks only have to wait for each
 * other if the squares of nine chunks around them touch. Here all others go at the same time.
 *
 * <p>Which of two neighbours comes first is up to chance, as in the game. Chunks with a part of a structure stay on the game's own
 * thread, because the parts of one structure remember things from one chunk to the next.
 */
public final class Planting {
	private static final int NEIGHBOURS = 1;

	private final AreaQueue areas = new AreaQueue();
	private final Executor gameThread;

	public interface Has {
		Planting pneumono$planting();
	}

	/** Every dimension has a thread of its own for this, and that is the only one that may call the methods here. */
	public Planting(Executor gameThread) {
		this.gameThread = gameThread;
	}

	public CompletableFuture<ChunkAccess> plant(ChunkGenerator generator, ChunkAccess chunk, Supplier<CompletableFuture<ChunkAccess>> game) {
		boolean several = several(generator);
		if (!several && areas.isEmpty()) return game.get();
		var place = chunk.getPos();
		int x = place.getMinBlockX() >> 4, z = place.getMinBlockZ() >> 4;
		boolean structures = chunk.getAllReferences().values().stream().anyMatch(starts -> !starts.isEmpty());
		return (several && !structures ? areas.elsewhere(x, z, NEIGHBOURS, Util.backgroundExecutor(), game) : areas.here(x, z, NEIGHBOURS, gameThread, game))
				.thenCompose(Function.identity());
	}

	/** For the game's other steps that look at blocks. They stay on its own thread, but have to wait until nothing changes there any more. */
	public CompletableFuture<ChunkAccess> look(ChunkAccess chunk, boolean neighbours, Supplier<CompletableFuture<ChunkAccess>> game) {
		if (areas.isEmpty()) return game.get();
		var place = chunk.getPos();
		return areas.here(place.getMinBlockX() >> 4, place.getMinBlockZ() >> 4, neighbours ? NEIGHBOURS : 0, gameThread, game).thenCompose(Function.identity());
	}

	/** The world is closing. Whatever has not started yet is not needed any more. */
	public void close() {
		areas.close();
	}

	private static boolean several(ChunkGenerator generator) {
		return Modules.FAST_WORLD_LOAD.on() && generator.getClass() == NoiseBasedChunkGenerator.class && OnlyTheGame.PLANTS;
	}

	/** What other mods add to the land may count on having a thread to itself. And some mods bring a way of their own to make several chunks at a time. */
	private static final class OnlyTheGame {
		static final boolean PLANTS = List.of("c2me", "moonrise").stream().noneMatch(FabricLoader.getInstance()::isModLoaded)
				&& BuiltInRegistries.REGISTRY.entrySet().stream().filter(entry -> entry.getKey().identifier().getPath().startsWith("worldgen/"))
				.allMatch(entry -> entry.getValue().keySet().stream().allMatch(key -> key.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)));
	}
}
