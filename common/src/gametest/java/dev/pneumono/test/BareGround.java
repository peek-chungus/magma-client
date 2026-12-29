package dev.pneumono.test;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers every chunk as it was with its hills and caves, before anything grew on it. What grows depends on which chunk is
 * finished first, also in the game itself. The bare ground does not, so it has to be the same in every world with the same seed.
 */
public final class BareGround {
	private static final Map<ChunkPos, Integer> CHUNKS = new ConcurrentHashMap<>();
	private static volatile boolean watching;

	private BareGround() {}

	/** Called where the game makes it, on several threads. */
	public static CompletableFuture<ChunkAccess> made(CompletableFuture<ChunkAccess> making) {
		return watching ? making.whenComplete((chunk, failure) -> {
			if (chunk != null) CHUNKS.put(chunk.getPos(), look(chunk));
		}) : making;
	}

	static void watch() {
		CHUNKS.clear();
		watching = true;
	}

	/** Every chunk that was made since then, by its place, with a number that stands for all its blocks and heights. */
	static Map<ChunkPos, Integer> stop() {
		watching = false;
		return Map.copyOf(CHUNKS);
	}

	private static int look(ChunkAccess chunk) {
		int hash = 1;
		for (LevelChunkSection section : chunk.getSections()) {
			for (int i = 0; i < 4096; i++) hash = 31 * hash + (section.hasOnlyAir() ? 0 : Block.getId(section.getBlockState(i & 15, i >> 8, i >> 4 & 15)));
		}
		// The order of the entries is always the same, because the keys are an enum.
		for (var height : chunk.getHeightmaps()) hash = 31 * hash + Arrays.hashCode(height.getValue().getRawData());
		return hash;
	}
}
