package dev.pneumono.test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** What the game made around a place, to compare it with what it makes there in another world with the same seed. */
record Land(String biomesAndStructures, char[] blocks) {
	/** The chunks have to be there already, or the server waits for them. The radius is in chunks. */
	static Land around(ServerLevel level, BlockPos center, int radius) {
		return new Land(biomesAndStructures(level, center, radius), blocks(level, center, radius));
	}

	/** Whether these chunks are ready to be compared. */
	static boolean isThere(ServerLevel level, BlockPos center, int radius) {
		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) if (level.getChunkSource().getChunkNow((center.getX() >> 4) + x, (center.getZ() >> 4) + z) == null) return false;
		}
		return true;
	}

	/**
	 * What is wrong with this land, if the other one is right. Trees, plants and kinds of stone depend on which chunk was finished
	 * first, so two worlds that the game itself makes from the same seed differ in about 3 of 1000 blocks. The ground hardly does:
	 * the last number is how many of its blocks may be different.
	 */
	List<String> problems(String what, Land right, int groundAllowed) {
		List<String> problems = new ArrayList<>();
		if (!biomesAndStructures.equals(right.biomesAndStructures)) problems.add(what + " has other biomes or structures");
		int different = 0, ground = 0;
		Map<String, Integer> kinds = new TreeMap<>();
		for (int i = 0; i < blocks.length; i++) {
			if (blocks[i] == right.blocks[i]) continue;
			different++;
			if (isGround(blocks[i]) == isGround(right.blocks[i])) continue;
			ground++;
			kinds.merge(name(blocks[i]) + " for " + name(right.blocks[i]), 1, Integer::sum);
		}
		System.out.printf("LAND %s: %d of %d blocks differ, %d of them ground %s%n", what, different, blocks.length, ground, kinds);
		if (ground > groundAllowed) problems.add(what + " has other ground in " + ground + " of " + blocks.length + " places");
		return problems;
	}

	private static String name(char id) {
		return BuiltInRegistries.BLOCK.getKey(Block.stateById(id).getBlock()).getPath();
	}

	private static boolean isGround(char id) {
		BlockState state = Block.stateById(id);
		return state.canOcclude() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS);
	}

	private static String biomesAndStructures(ServerLevel level, BlockPos center, int radius) {
		List<String> found = new ArrayList<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (LevelChunk chunk : chunks(level, center, radius)) {
			for (int y = level.getMinY(); y <= level.getMaxY(); y += 16) {
				for (int i = 0; i < 16; i++) {
					pos.set(chunk.getPos().getMinBlockX() + i % 4 * 4, y, chunk.getPos().getMinBlockZ() + i / 4 * 4);
					found.add(level.getBiome(pos).unwrapKey().orElseThrow().toString());
				}
			}
			chunk.getAllStarts().forEach((structure, start) -> {
				if (!start.getPieces().isEmpty()) found.add(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(structure) + " " + start.getBoundingBox() + " " + start.getPieces().size());
			});
		}
		return String.join("\n", found);
	}

	static char[] blocks(ServerLevel level, BlockPos center, int radius) {
		List<LevelChunk> chunks = chunks(level, center, radius);
		char[] blocks = new char[chunks.size() * level.getSectionsCount() * 4096];
		int n = 0;
		for (LevelChunk chunk : chunks) {
			for (LevelChunkSection section : chunk.getSections()) {
				for (int i = 0; i < 4096; i++) blocks[n++] = (char) Block.getId(section.getBlockState(i & 15, i >> 8, i >> 4 & 15));
			}
		}
		return blocks;
	}

	private static List<LevelChunk> chunks(ServerLevel level, BlockPos center, int radius) {
		List<LevelChunk> chunks = new ArrayList<>();
		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) chunks.add(level.getChunk((center.getX() >> 4) + x, (center.getZ() >> 4) + z));
		}
		return chunks;
	}
}
