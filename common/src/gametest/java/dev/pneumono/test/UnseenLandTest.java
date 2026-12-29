package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.test.server.DistanceManagerAccess;
import dev.pneumono.test.server.ThrottlingChunkTaskDispatcherAccess;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A player lands where nobody has been before. Our client makes more chunks there at a time than the game does, and they have to be the same ones. */
public final class UnseenLandTest implements FabricClientGameTest {
	private static final String SEED = "8675309";
	private static final BlockPos PLACE = new BlockPos(8000, 200, -8000);
	private static final int DISTANCE = 8;
	private static final int COMPARE = 6;
	/** There are sulfur caves here on 26.4. Their walls are made after the ground, and the game itself made up to 1200 blocks of them another way each time. */
	private static final int MAX_GROUND_DIFFERENCE = 5000;
	/** The game never loads more chunks for a player at a time. */
	private static final int GAME = 4;
	/** In ticks. Making this many chunks takes a while on a slow computer. */
	private static final int TIMEOUT = 2400;

	private volatile boolean running;
	private volatile int most;

	private record Made(Land land, Map<ChunkPos, Integer> bareGround, int atOnce) {}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			// Then nothing falls, flows or grows until the test has looked.
			if (running) server.tickRateManager().setFrozen(true);
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (running) most = Math.max(most, loading(server));
		});
		running = true;
		int distance = context.computeOnClient(minecraft -> minecraft.options.renderDistance().get());
		List<String> problems = new ArrayList<>();
		try {
			Made game = make(context, false);
			Made ours = make(context, true);
			if (game.atOnce > GAME) problems.add("with the feature off, " + game.atOnce + " chunks were loaded at a time");
			if (ours.atOnce <= GAME) problems.add("no more than " + ours.atOnce + " chunks were loaded at a time");
			problems.addAll(ours.land.problems("land that was made with more chunks at a time", game.land, MAX_GROUND_DIFFERENCE));
			compareGround(game.bareGround, ours.bareGround, problems);
		} finally {
			running = false;
			Modules.FAST_WORLD_LOAD.enabled.reset();
			context.runOnClient(minecraft -> minecraft.options.renderDistance().set(distance));
		}
		if (!problems.isEmpty()) throw new AssertionError(String.join("\n", problems));
	}

	private Made make(ClientGameTestContext context, boolean fast) {
		Modules.FAST_WORLD_LOAD.enabled.set(fast);
		context.runOnClient(minecraft -> minecraft.options.renderDistance().set(2));
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> settings.setSeed(SEED)).create()) {
			most = 0;
			BareGround.watch();
			context.runOnClient(minecraft -> minecraft.options.renderDistance().set(DISTANCE));
			world.getServer().runCommand("gamemode spectator @a");
			world.getServer().runCommand("tp @a %d %d %d".formatted(PLACE.getX(), PLACE.getY(), PLACE.getZ()));
			long start = System.nanoTime();
			for (int tick = 0; !world.getServer().computeOnServer(server -> Land.isThere(server.overworld(), PLACE, DISTANCE)); tick++) {
				if (tick == TIMEOUT) throw new AssertionError("the land did not load");
				context.waitTick();
			}
			System.out.printf("LAND with the feature %s: %.1f s, up to %d chunks at a time%n", fast ? "on" : "off", (System.nanoTime() - start) / 1e9, most);
			Map<ChunkPos, Integer> bareGround = BareGround.stop();
			return new Made(world.getServer().computeOnServer(server -> Land.around(server.overworld(), PLACE, COMPARE)), bareGround, most);
		}
	}

	private static void compareGround(Map<ChunkPos, Integer> game, Map<ChunkPos, Integer> ours, List<String> problems) {
		List<ChunkPos> both = game.keySet().stream().filter(ours::containsKey).toList();
		List<ChunkPos> missing = ChunkPos.rangeClosed(new ChunkPos(PLACE.getX() >> 4, PLACE.getZ() >> 4), DISTANCE).filter(chunk -> !both.contains(chunk)).toList();
		List<ChunkPos> different = both.stream().filter(chunk -> !game.get(chunk).equals(ours.get(chunk))).toList();
		System.out.printf("LAND the bare ground is the same in %d of %d chunks%n", both.size() - different.size(), both.size());
		if (!missing.isEmpty()) problems.add("nobody saw how these chunks were made: " + missing);
		if (!different.isEmpty()) problems.add("the bare ground of " + different.size() + " of " + both.size() + " chunks is different: " + different);
	}

	private static int loading(MinecraftServer server) {
		var chunks = (DistanceManagerAccess) server.overworld().getChunkSource().chunkMap.getDistanceManager();
		return ((ThrottlingChunkTaskDispatcherAccess) chunks.pneumono$chunksForPlayers()).pneumono$loading().size();
	}
}
