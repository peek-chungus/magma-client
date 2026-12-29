package dev.pneumono.test;

import dev.pneumono.client.Modules;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Our client places trees, plants and ores with several threads. The game's single thread then does the same in a second world, in
 * the same order, and every block has to be the same.
 */
public final class PlantingTest implements FabricClientGameTest {
	private static final String SEED = "8675309";
	/** Woods with caves and structures below, and islands in the End. There the light starts while the next chunk is still being planted, more often than anywhere else. */
	private static final List<Place> PLACES = List.of(new Place("woods", Level.OVERWORLD, new ChunkPos(500, -500)), new Place("the End", Level.END, new ChunkPos(0, 70)));
	private static final int RADIUS = 6;
	private static final int CHUNKS = (2 * RADIUS + 1) * (2 * RADIUS + 1);
	/** In ticks. Making this many chunks takes a while on a slow computer. */
	private static final int TIMEOUT = 2400;

	private volatile boolean running;

	private record Place(String name, ResourceKey<Level> dimension, ChunkPos middle) {}

	private record Made(Map<ChunkPos, Grown> chunks, PlantOrder.Seen plants) {}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			// Then nothing falls, flows or grows until the test has looked.
			if (running) server.tickRateManager().setFrozen(true);
		});
		running = true;
		List<String> problems = new ArrayList<>();
		try {
			for (Place place : PLACES) {
				Made ours = make(context, place, true, null);
				Made game = make(context, place, false, ours.plants.order());
				compare(place, ours, game, problems);
			}
		} finally {
			running = false;
			Modules.FAST_WORLD_LOAD.enabled.reset();
		}
		if (!problems.isEmpty()) throw new AssertionError(String.join("\n", problems));
	}

	private static Made make(ClientGameTestContext context, Place place, boolean fast, @Nullable List<ChunkPos> order) {
		Modules.FAST_WORLD_LOAD.enabled.set(fast);
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> settings.setSeed(SEED)).create()) {
			Grown.watch();
			// The chunks next to the last ones get their plants as well, or those would not be finished.
			PlantOrder.watch(place.middle, RADIUS + 1, order);
			long start = System.nanoTime();
			world.getServer().runOnServer(server -> server.getLevel(place.dimension).getChunkSource().addTicketWithRadius(TicketType.FORCED, place.middle, RADIUS));
			for (int tick = 0; !world.getServer().computeOnServer(server -> Land.isThere(server.getLevel(place.dimension), place.middle.getWorldPosition(), RADIUS)); tick++) {
				if (tick == TIMEOUT) throw new AssertionError("the land did not load");
				context.waitTick();
			}
			double seconds = (System.nanoTime() - start) / 1e9;
			Made made = new Made(Grown.stop(), PlantOrder.stop());
			System.out.printf("PLANTS %s with the feature %s: %.1f s, %d chunks, up to %d at a time%n", place.name, fast ? "on" : "off", seconds, made.plants.order().size(), made.plants.atOnce());
			return made;
		}
	}

	private static void compare(Place place, Made ours, Made game, List<String> problems) {
		if (!ours.plants.order().equals(game.plants.order())) problems.add(place.name + ": the game did not follow the same order");
		if (ours.plants.atOnce() < 2) problems.add(place.name + ": our client planted with one thread");
		if (game.plants.atOnce() > 1) problems.add(place.name + ": the game planted with several threads");
		int chunks = 0, blocks = 0, rest = 0, light = 0, gameLight = 0;
		Map<String, Integer> kinds = new TreeMap<>();
		for (ChunkPos chunk : ChunkPos.rangeClosed(place.middle, RADIUS).toList()) {
			Grown one = ours.chunks.get(chunk), other = game.chunks.get(chunk);
			if (one == null || other == null) continue;
			chunks++;
			blocks += one.differences(other, kinds);
			if (!one.rest().equals(other.rest())) rest++;
			light += one.wrongLight();
			gameLight += other.wrongLight();
		}
		System.out.printf("PLANTS %s: %d blocks of %d chunks are different, and the rest of %d chunks. The light starts at the wrong height in %d columns, and in %d when the game does it%n", place.name, blocks, chunks, rest, light, gameLight);
		if (chunks != CHUNKS) problems.add(place.name + ": only " + chunks + " of " + CHUNKS + " chunks were made in both worlds");
		if (blocks > 0) problems.add(place.name + ": " + blocks + " blocks are different: " + kinds);
		if (rest > 0) problems.add(place.name + ": the chests, spawners or heights of " + rest + " chunks are different");
		if (light > 0) problems.add(place.name + ": the light starts at the wrong height in " + light + " columns");
	}
}
