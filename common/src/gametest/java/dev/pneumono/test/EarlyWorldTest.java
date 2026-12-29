package dev.pneumono.test;

import com.mojang.serialization.JsonOps;
import dev.pneumono.client.Modules;
import dev.pneumono.client.early.EarlyServer;
import dev.pneumono.client.platform.Game;
import dev.pneumono.client.platform.GameData;
import dev.pneumono.test.server.CreateWorldScreenAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.impl.client.gametest.context.TestSingleplayerContextImpl;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.fabricmc.fabric.impl.client.gametest.world.TestWorldSaveImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * Worlds that are made while the player is still on the Create World screen. Pressing Create must give the same world as the
 * game makes by itself, whatever the player did before that.
 */
public final class EarlyWorldTest implements FabricClientGameTest {
	private static final String SEED = "8675309";
	/** The game lets the player in when this many chunks in each direction are there. */
	private static final int NEAREST = 3;
	private static final int NEAREST_CHUNKS = (2 * NEAREST + 1) * (2 * NEAREST + 1);
	/** Room for sand that fell or grass that grew in the few ticks before the test looked. */
	private static final int MAX_GROUND_DIFFERENCE = 50;
	/** In ticks. Making a world takes a while on a slow computer. */
	private static final int TIMEOUT = 1200;

	private static volatile Consumer<Minecraft> inTick;
	private static volatile boolean freeze;

	private final List<String> problems = new ArrayList<>();

	/** What the game generated around the spawn point. */
	private record Generated(BlockPos spawn, String biomesAndStructures, char[] blocks) {}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			Consumer<Minecraft> action = inTick;
			inTick = null;
			if (action != null) action.accept(minecraft);
		});
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			if (freeze) server.tickRateManager().setFrozen(true);
		});
		Modules.FAST_WORLD_LOAD.enabled.set(true);
		EarlyWorlds.allow(true);
		try {
			Generated early = takenOver(context);
			compare("a world the game made after the settings changed at the last moment", changedAtTheLastMoment(context), early);
			compare("a world that was taken over while it looked for a spawn point", takenOverAtTheStart(context), early);
			cancelled(context);
		} finally {
			EarlyWorlds.allow(false);
			Modules.FAST_WORLD_LOAD.enabled.reset();
		}
		if (!problems.isEmpty()) throw new AssertionError(String.join("\n", problems));
	}

	/** The normal case: the world is there when the player presses Create. Afterwards it has to be saved like any other. */
	private Generated takenOver(ClientGameTestContext context) {
		open(context);
		context.runOnClient(minecraft -> {
			settings().setSeed(SEED);
			GameRules rules = settings().getGameRules().copy(settings().getSettings().dataConfiguration().enabledFeatures());
			rules.set(GameRules.ADVANCE_TIME, false, null);
			settings().setGameRules(rules);
		});
		waitForChunks(context, NEAREST_CHUNKS + 10);
		EarlyServer early = context.computeOnClient(minecraft -> EarlyWorlds.server());
		// These don't matter to the world itself, so it must not start over.
		context.runOnClient(minecraft -> {
			settings().setName("Made early");
			settings().setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
		});
		context.waitTicks(10);
		Path folder = folder(context);
		screenLoadedLater(context);
		context.clickScreenButton("selectWorld.create");

		Generated generated;
		char[] left;
		TestSingleplayerContext world = playing(context, folder);
		try (world) {
			check(context.computeOnClient(minecraft -> minecraft.getSingleplayerServer() == early), "the world that was ready was not used");
			generated = generated(world);
			for (String command : List.of("tick freeze", "give @a minecraft:diamond 7", "setworldspawn 8 200 8")) world.getServer().runCommand(command);
			context.waitTicks(5);
			world.getServer().runOnServer(server -> {
				settingsArrived(server, "the new world");
				itemsBelongTo(server, "the new world");
			});
			check(context.computeOnClient(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.CREATIVE), "the player is not in creative mode");
			context.takeScreenshot("early-world");
			left = world.getServer().computeOnServer(server -> blocks(server.overworld(), generated.spawn));
		}
		context.waitFor(EarlyWorldTest::nothingLeft);

		freeze = true;
		try (TestSingleplayerContext again = world.getWorldSave().open()) {
			Chunks.waitFor(again);
			again.getServer().runOnServer(server -> {
				settingsArrived(server, "the saved world");
				check(server.getWorldData().overworldData().getRespawnData().pos().equals(new BlockPos(8, 200, 8)), "the world spawn was not saved");
				check(server.getPlayerList().getPlayers().getFirst().getInventory().countItem(Items.DIAMOND) == 7, "the player's items were not saved");
				check(Arrays.equals(blocks(server.overworld(), generated.spawn), left), "blocks changed while the world was saved and opened again");
			});
		} finally {
			freeze = false;
		}
		return generated;
	}

	/** Another world is ready, and the player presses Create in the same moment as changing the settings back. */
	private Generated changedAtTheLastMoment(ClientGameTestContext context) {
		open(context);
		context.runOnClient(minecraft -> setType(WorldPresets.FLAT));
		waitForChunks(context, NEAREST_CHUNKS);
		Path folder = folder(context);
		inTick = minecraft -> {
			setType(WorldPresets.NORMAL);
			settings().setSeed(SEED);
			pressCreate();
		};
		try (TestSingleplayerContext world = playing(context, folder)) {
			check(context.computeOnClient(minecraft -> !(minecraft.getSingleplayerServer() instanceof EarlyServer)), "a world was used that was made with other settings");
			check(context.computeOnClient(EarlyWorldTest::nothingLeft), "files were left behind by the world that was thrown away");
			world.getServer().runOnServer(server -> itemsBelongTo(server, "a world the game made"));
			return generated(world);
		}
	}

	/** The player is still typing, so nothing is made yet, and then presses Create. */
	private Generated takenOverAtTheStart(ClientGameTestContext context) {
		open(context);
		int[] typed = {0};
		context.waitFor(minecraft -> {
			if (EarlyWorlds.waiting() && !ThreadingImpl.isServerRunning) return true;
			if (!EarlyWorlds.none()) settings().setSeed("typing " + typed[0]++);
			return false;
		});
		Path folder = folder(context);
		screenLoadedLater(context);
		inTick = minecraft -> {
			settings().setSeed(SEED);
			pressCreate();
		};
		try (TestSingleplayerContext world = playing(context, folder)) {
			check(context.computeOnClient(minecraft -> minecraft.getSingleplayerServer() instanceof EarlyServer), "the world that had just started was not used");
			world.getServer().runOnServer(server -> itemsBelongTo(server, "a world that was taken over at the start"));
			return generated(world);
		}
	}

	private void cancelled(ClientGameTestContext context) {
		open(context);
		context.runOnClient(minecraft -> setType(WorldPresets.FLAT));
		waitForChunks(context, 1);
		List<Path> saves = context.computeOnClient(minecraft -> files(minecraft.getLevelSource().getBaseDir()));
		context.runOnClient(minecraft -> ((CreateWorldScreen) Game.screen()).popScreen());
		context.waitFor(minecraft -> !ThreadingImpl.isServerRunning && nothingLeft(minecraft));
		check(saves.equals(context.computeOnClient(minecraft -> files(minecraft.getLevelSource().getBaseDir()))), "a cancelled world was saved");
	}

	private void settingsArrived(MinecraftServer server, String where) {
		check(server.getWorldData().getLevelName().equals("Made early"), where + " is called " + server.getWorldData().getLevelName());
		check(server.getWorldData().getGameType() == GameType.CREATIVE, where + " is not in creative mode");
		check(server.getWorldData().isAllowCommands(), where + " does not allow commands");
		check(!server.overworld().getGameRules().get(GameRules.ADVANCE_TIME), where + " has other game rules");
		check(server.overworld().getSeed() == Long.parseLong(SEED), where + " has another seed");
	}

	/** Item properties are shared by the whole game, and point into the data of one world. That must be the one being played. */
	private void itemsBelongTo(MinecraftServer server, String where) {
		var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
		List<String> wrong = new ArrayList<>();
		for (Item item : BuiltInRegistries.ITEM) {
			DataComponentMap.CODEC.encodeStart(ops, item.components()).ifError(error -> wrong.add(item + ": " + error.message()));
		}
		check(wrong.isEmpty(), wrong.size() + " items in " + where + " belong to another one, such as " + (wrong.isEmpty() ? null : wrong.getFirst()));
	}

	private void compare(String what, Generated other, Generated early) {
		// Its height is that of a tree if one grew there, and that is left to chance as well.
		check(other.spawn.getX() == early.spawn.getX() && other.spawn.getZ() == early.spawn.getZ(), what + " has its spawn point at " + other.spawn + " instead of " + early.spawn);
		check(other.biomesAndStructures.equals(early.biomesAndStructures), what + " has other biomes or structures");
		int blocks = 0, ground = 0;
		for (int i = 0; i < early.blocks.length; i++) {
			if (other.blocks[i] == early.blocks[i]) continue;
			blocks++;
			if (isGround(other.blocks[i]) != isGround(early.blocks[i])) ground++;
		}
		System.out.printf("EARLYWORLD %s: %d of %d blocks differ, %d of them ground%n", what, blocks, early.blocks.length, ground);
		check(ground <= MAX_GROUND_DIFFERENCE, what + " has other ground in " + ground + " of " + early.blocks.length + " places");
	}

	/**
	 * Trees, plants and kinds of stone depend on which chunk was finished first, so two worlds that the game makes from the same
	 * seed differ in about 15,000 of these 4.8 million blocks. The ground is the same every time.
	 */
	private static boolean isGround(char id) {
		BlockState state = Block.stateById(id);
		return state.canOcclude() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS);
	}

	private static Generated generated(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos spawn = server.getWorldData().overworldData().getRespawnData().pos();
			return new Generated(spawn, biomesAndStructures(level, spawn), blocks(level, spawn));
		});
	}

	private static String biomesAndStructures(ServerLevel level, BlockPos center) {
		List<String> found = new ArrayList<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (LevelChunk chunk : nearest(level, center)) {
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

	static char[] blocks(ServerLevel level, BlockPos center) {
		List<LevelChunk> chunks = nearest(level, center);
		char[] blocks = new char[chunks.size() * level.getSectionsCount() * 4096];
		int n = 0;
		for (LevelChunk chunk : chunks) {
			for (LevelChunkSection section : chunk.getSections()) {
				for (int i = 0; i < 4096; i++) blocks[n++] = (char) Block.getId(section.getBlockState(i & 15, i >> 8, i >> 4 & 15));
			}
		}
		return blocks;
	}

	private static List<LevelChunk> nearest(ServerLevel level, BlockPos center) {
		List<LevelChunk> chunks = new ArrayList<>();
		for (int x = -NEAREST; x <= NEAREST; x++) {
			for (int z = -NEAREST; z <= NEAREST; z++) chunks.add(level.getChunk((center.getX() >> 4) + x, (center.getZ() >> 4) + z));
		}
		return chunks;
	}

	private static void open(ClientGameTestContext context) {
		context.waitFor(minecraft -> !ThreadingImpl.isServerRunning);
		context.runOnClient(minecraft -> CreateWorldScreen.openFresh(minecraft, () -> Game.setScreen(new TitleScreen())));
	}

	private static WorldCreationUiState settings() {
		return ((CreateWorldScreen) Game.screen()).getUiState();
	}

	private static void setType(ResourceKey<WorldPreset> type) {
		settings().setWorldType(new WorldCreationUiState.WorldTypeEntry(settings().getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(type)));
	}

	/** The whole game uses the data that was loaded last. Usually that is the early world's, but the screen loads some too when data packs change. */
	private static void screenLoadedLater(ClientGameTestContext context) {
		context.runOnClient(minecraft -> GameData.makeCurrent(settings().getSettings()));
	}

	/** Waits until the world for the current settings has this many chunks. */
	private static void waitForChunks(ClientGameTestContext context, int chunks) {
		context.waitFor(minecraft -> EarlyWorlds.chunksReady() >= chunks, TIMEOUT);
	}

	private static Path folder(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.getLevelSource().getBaseDir().resolve(settings().getTargetFolder()));
	}

	/** Has to run in a client tick. In the test API's own tasks, the client can't wait for the server. */
	private static void pressCreate() {
		((CreateWorldScreenAccess) Game.screen()).pneumono$create();
	}

	private static TestSingleplayerContext playing(ClientGameTestContext context, Path folder) {
		context.waitFor(minecraft -> minecraft.level != null && !(Game.screen() instanceof LevelLoadingScreen), TIMEOUT);
		MinecraftServer server = context.computeOnClient(Minecraft::getSingleplayerServer);
		TestSingleplayerContext world = new TestSingleplayerContextImpl(context, new TestWorldSaveImpl(context, folder), server);
		Chunks.waitFor(world);
		return world;
	}

	private static boolean nothingLeft(Minecraft minecraft) {
		return files(minecraft.gameDirectory.toPath().resolve("pneumono").resolve("early-world")).isEmpty();
	}

	private static List<Path> files(Path folder) {
		if (!Files.isDirectory(folder)) return List.of();
		try (var files = Files.list(folder)) {
			return files.sorted().toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private void check(boolean ok, String problem) {
		if (!ok) problems.add(problem);
	}
}
