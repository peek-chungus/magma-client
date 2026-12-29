package dev.pneumono.client.early;

import dev.pneumono.test.WorldLoadTest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What the client practices on the title screen works without a world, and the land that it makes is like real land. */
public final class PracticeTest implements FabricClientGameTest {
	private static final Set<Block> INSIDE = Set.of(Blocks.STONE, Blocks.DEEPSLATE, Blocks.TUFF, Blocks.WATER, Blocks.LAVA, Blocks.BEDROCK, Blocks.AIR);
	private static final int BOTTOM = -64, TOP = 319;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.special()) return;
		context.waitFor(minecraft -> Practice.worked(), 1200);

		PracticeLand land = new PracticeLand();
		Set<Object> biomes = new HashSet<>();
		for (ChunkPos place : List.of(new ChunkPos(0, 0), new ChunkPos(100, -300), new ChunkPos(-2000, 50))) {
			ProtoChunk chunk = land.make(place);
			chunk.getSection(chunk.getSectionIndex(64)).getBiomes().getAll(biome -> biomes.add(biome.unwrapKey().orElseThrow()));
			Set<Block> kinds = new HashSet<>();
			int full = 0;
			BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
			for (int x = place.getMinBlockX(); x <= place.getMaxBlockX(); x++) {
				for (int z = place.getMinBlockZ(); z <= place.getMaxBlockZ(); z++) {
					check(chunk.getBlockState(at.set(x, BOTTOM, z)).is(Blocks.BEDROCK), "there is no bedrock at " + at);
					check(chunk.getBlockState(at.set(x, TOP, z)).isAir(), "there is no sky at " + at);
					for (int y = BOTTOM; y < 0; y++) {
						if (!chunk.getBlockState(at.set(x, y, z)).isAir()) full++;
					}
					for (int y = 0; y < TOP; y++) kinds.add(chunk.getBlockState(at.set(x, y, z)).getBlock());
				}
			}
			check(full > 16 * 16 * -BOTTOM / 2, "most of the ground is missing at " + place + ": only " + full + " blocks");
			kinds.removeAll(INSIDE);
			check(!kinds.isEmpty(), "there is nothing on top of the stone at " + place);
		}
		check(biomes.size() > 1, "every place is " + biomes);
	}

	private static void check(boolean right, String problem) {
		if (!right) throw new AssertionError(problem);
	}
}
