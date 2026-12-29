package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.Game;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * While a player stands in a nether portal or looks at "You died!", the land they are going to has to get ready, and has to be put
 * away again if they stay. They still have to come out at the same place as always.
 */
public final class NextPlaceTest implements FabricClientGameTest {
	/** As far around the player as the game loads the land at the other end of a portal. */
	private static final int NEAREST = 3;
	private static final int NEAREST_CHUNKS = (2 * NEAREST + 1) * (2 * NEAREST + 1);
	/** In ticks. Making a piece of the Nether takes a while on a slow computer. */
	private static final int TIMEOUT = 1200;
	private static final int LONG_ENOUGH = 60;
	/** A player who came out of a portal has to stay outside for half a second before the next one works. */
	private static final int REST = 20;
	/** Above all land, also in the Nether. */
	private static final int HEIGHT = 200;
	/** 128 blocks is as far as the game looks for a portal on the way back. */
	private static final int NEXT_TO_IT = 10;

	private final List<String> problems = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			waitInPortals(context, world, 2 * TIMEOUT);
			Modules.FAST_WORLD_LOAD.enabled.set(false);
			stepIn(context, world, Level.OVERWORLD, 8000);
			context.waitTicks(LONG_ENOUGH);
			check(ready(world, Level.NETHER, 1000) == 0, "with the feature off, land in the Nether was loaded before the player was there");
			stepOut(context, world);

			Modules.FAST_WORLD_LOAD.enabled.set(true);
			stepIn(context, world, Level.OVERWORLD, 16000);
			waitFor(context, "the land at the other end of the portal did not get ready", () -> ready(world, Level.NETHER, 2000) == NEAREST_CHUNKS);
			check(isIn(world, Level.OVERWORLD), "the player went through the portal too early");
			stepOut(context, world);
			waitFor(context, "the land at the other end was not put away again", () -> ready(world, Level.NETHER, 2000) == 0);

			waitInPortals(context, world, 80);
			stepIn(context, world, Level.OVERWORLD, 24000);
			arrive(context, world, Level.NETHER, 3000, 32);
			check(!wasMade(world, Level.NETHER, 24000), "the game made a chunk in the Nether at the place where the player was in the Overworld");

			// This portal belongs to a place 80 blocks from the one that the player came through.
			stepOut(context, world);
			waitFor(context, "the land that the player left is still loaded", () -> ready(world, Level.OVERWORLD, 24000) == 0);
			waitInPortals(context, world, 2 * TIMEOUT);
			stepIn(context, world, Level.NETHER, 3000 + NEXT_TO_IT);
			waitFor(context, "the land at the player's old portal did not get ready", () -> ready(world, Level.OVERWORLD, 24000) == NEAREST_CHUNKS);
			check(isIn(world, Level.NETHER), "the player went back through the portal too early");
			waitInPortals(context, world, 80);
			arrive(context, world, Level.OVERWORLD, 24000, 3);
			check(!wasMade(world, Level.OVERWORLD, 3000 + NEXT_TO_IT), "the game made a chunk in the Overworld at the place where the player was in the Nether");

			waitFor(context, "the spawn point is still loaded", () -> ready(world, Level.OVERWORLD, 0) == 0);
			command(world, Level.OVERWORLD, "kill @a");
			context.waitForScreen(DeathScreen.class);
			// The player leaves the world a second after their death. Whatever counts on from there has to keep the land loaded.
			context.waitTicks(LONG_ENOUGH);
			waitFor(context, "the land at the spawn point did not get ready after a death", () -> ready(world, Level.OVERWORLD, 0) == NEAREST_CHUNKS);
			context.waitTicks(LONG_ENOUGH);
			check(ready(world, Level.OVERWORLD, 0) == NEAREST_CHUNKS, "the land at the spawn point was put away while the player was still dead");
			context.runOnClient(minecraft -> minecraft.player.respawn());
			waitFor(context, "the player did not come back to the spawn point", () -> player(world, player -> !player.isDeadOrDying() && player.level().dimension() == Level.OVERWORLD && Math.abs(player.getX()) < 32));
			context.waitFor(minecraft -> minecraft.level.dimension() == Level.OVERWORLD && Game.screen() == null, TIMEOUT);
		} finally {
			Modules.FAST_WORLD_LOAD.enabled.reset();
		}
		if (!problems.isEmpty()) throw new AssertionError(String.join("\n", problems));
	}

	/** With a long time, a slow computer gets the land ready while the player still stands in the portal. */
	private static void waitInPortals(ClientGameTestContext context, TestSingleplayerContext world, int ticks) {
		command(world, Level.OVERWORLD, "gamerule players_nether_portal_default_delay " + ticks);
	}

	/** Builds a portal high up, and puts the player into it. */
	private static void stepIn(ClientGameTestContext context, TestSingleplayerContext world, ResourceKey<Level> dimension, int x) {
		command(world, dimension, "gamemode spectator @a");
		command(world, dimension, "tp @a %d %d 0".formatted(x, HEIGHT + 10));
		waitFor(context, "the land around the portal did not load", () -> ready(world, dimension, x) == NEAREST_CHUNKS);
		command(world, dimension, "fill %d %d 0 %d %d 0 obsidian".formatted(x - 1, HEIGHT - 1, x + 2, HEIGHT + 3));
		command(world, dimension, "fill %d %d 0 %d %d 0 nether_portal[axis=x]".formatted(x, HEIGHT, x + 1, HEIGHT + 2));
		command(world, dimension, "gamemode survival @a");
		command(world, dimension, "tp @a %d %d 0.5".formatted(x + 1, HEIGHT));
	}

	/** Puts the player on top of the portal. Only after a rest there they can be a spectator, because those go through a portal at once. */
	private static void stepOut(ClientGameTestContext context, TestSingleplayerContext world) {
		command(world, Level.OVERWORLD, "execute as @a at @s run tp @s ~ ~4 ~");
		context.waitTicks(REST);
	}

	/** Waits until the player came through the portal, which has to be this close to the place. */
	private void arrive(ClientGameTestContext context, TestSingleplayerContext world, ResourceKey<Level> dimension, int x, int distance) {
		waitFor(context, "the player did not go through the portal", () -> isIn(world, dimension));
		check(player(world, player -> Math.abs(player.getX() - x) <= distance && player.level().getBlockState(player.blockPosition()).is(Blocks.NETHER_PORTAL)), "the player came out at the wrong place");
		context.waitFor(minecraft -> minecraft.level.dimension() == dimension && Game.screen() == null, TIMEOUT);
	}

	private static void waitFor(ClientGameTestContext context, String problem, BooleanSupplier done) {
		for (int tick = 0; !done.getAsBoolean(); tick++) {
			if (tick == TIMEOUT) throw new AssertionError(problem);
			context.waitTick();
		}
	}

	/** How many of the chunks around this place are there. */
	private static int ready(TestSingleplayerContext world, ResourceKey<Level> dimension, int x) {
		return world.getServer().computeOnServer(server -> {
			int ready = 0;
			for (int i = -NEAREST; i <= NEAREST; i++) {
				for (int j = -NEAREST; j <= NEAREST; j++) if (server.getLevel(dimension).getChunkSource().getChunkNow((x >> 4) + i, j) != null) ready++;
			}
			return ready;
		});
	}

	/** Whether the game ever made the chunk at this place. */
	private static boolean wasMade(TestSingleplayerContext world, ResourceKey<Level> dimension, int x) {
		return world.getServer().computeOnServer(server -> {
			server.saveEverything(true, true, true);
			return server.getLevel(dimension).getChunkSource().chunkMap.read(new ChunkPos(x >> 4, 0)).join().isPresent();
		});
	}

	private static boolean isIn(TestSingleplayerContext world, ResourceKey<Level> dimension) {
		return player(world, player -> player.level().dimension() == dimension);
	}

	private static boolean player(TestSingleplayerContext world, Predicate<ServerPlayer> test) {
		return world.getServer().computeOnServer(server -> test.test(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void command(TestSingleplayerContext world, ResourceKey<Level> dimension, String command) {
		world.getServer().runCommand("execute in %s run %s".formatted(dimension.identifier(), command));
	}

	private void check(boolean ok, String problem) {
		if (!ok) problems.add(problem);
	}
}
