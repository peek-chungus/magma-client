package dev.pneumono.test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;

import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A chunk as it is once its neighbours have planted everything that reaches into it, and before the world starts to run there.
 *
 * @param rest what is in chests and spawners, how high everything is, and which blocks still have to look at their neighbours
 * @param wrongLight in how many of the 256 columns the light starts from the wrong height
 */
public record Grown(LevelChunkSection[] sections, String rest, int wrongLight) {
	private static final Map<ChunkPos, Grown> CHUNKS = new ConcurrentHashMap<>();
	private static volatile boolean watching;

	/** Called where the game goes on with such a chunk. */
	public static CompletableFuture<ChunkAccess> made(CompletableFuture<ChunkAccess> making) {
		return watching ? making.whenComplete((chunk, failure) -> {
			if (chunk != null) CHUNKS.put(chunk.getPos(), look(chunk));
		}) : making;
	}

	static void watch() {
		CHUNKS.clear();
		watching = true;
	}

	static Map<ChunkPos, Grown> stop() {
		watching = false;
		return Map.copyOf(CHUNKS);
	}

	private static Grown look(ChunkAccess chunk) {
		StringBuilder rest = new StringBuilder();
		for (var height : chunk.getHeightmaps()) rest.append(height.getKey()).append(Arrays.hashCode(height.getValue().getRawData())).append('\n');
		for (BlockPos pos : new TreeSet<>(chunk.getBlockEntitiesPos())) rest.append(pos.toShortString()).append(chunk.getBlockEntityNbtForSaving(pos, RegistryAccess.EMPTY)).append('\n');
		rest.append(Arrays.toString(chunk.getPostProcessing()));
		ChunkSkyLightSources right = new ChunkSkyLightSources(chunk);
		right.fillFrom(chunk);
		int wrongLight = 0;
		for (int i = 0; i < 256; i++) if (right.getLowestSourceY(i & 15, i >> 4) != chunk.getSkyLightSources().getLowestSourceY(i & 15, i >> 4)) wrongLight++;
		return new Grown(Arrays.stream(chunk.getSections()).map(LevelChunkSection::copy).toArray(LevelChunkSection[]::new), rest.toString(), wrongLight);
	}

	/** How many blocks differ from the other one. Adds what they are to the list. */
	int differences(Grown other, Map<String, Integer> kinds) {
		int different = 0;
		for (int n = 0; n < sections.length; n++) {
			if (sections[n].hasOnlyAir() && other.sections[n].hasOnlyAir()) continue;
			for (int i = 0; i < 4096; i++) {
				BlockState here = sections[n].getBlockState(i & 15, i >> 8, i >> 4 & 15), there = other.sections[n].getBlockState(i & 15, i >> 8, i >> 4 & 15);
				if (here == there) continue;
				different++;
				kinds.merge(name(here) + " for " + name(there), 1, Integer::sum);
			}
		}
		return different;
	}

	private static String name(BlockState state) {
		return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
	}
}
