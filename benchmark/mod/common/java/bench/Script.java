package bench;

import bench.mixin.CreateWorldScreenAccess;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * The whole test, run one step at a time from the end of each frame:
 * title screen, list of worlds, Create World screen, press Create, wait for the view to fill in, look around, fly, measure
 * memory, stand in a busy scene, quit. For a saved world: title screen, list of worlds, open it, wait for the view to fill in, quit.
 */
public final class Script {
	private static final Logger LOGGER = LoggerFactory.getLogger("client-benchmark");
	private static final long SEED = Long.getLong("benchmark.seed", 20261229);
	private static final double CREATE_WAIT = Double.parseDouble(System.getProperty("benchmark.createWait", "0"));
	/** Types another seed right before pressing Create, so a client that gets ready while the screen is open did so for nothing. */
	private static final boolean CHANGE_SEED = Boolean.getBoolean("benchmark.changeSeed");
	/** Opens the saved world in the list instead of making a new one. */
	private static final boolean OPEN_SAVED = Boolean.getBoolean("benchmark.openSaved");
	private static final boolean LOAD_ONLY = Boolean.getBoolean("benchmark.loadOnly");
	private static final double LOOK_SECONDS = Double.parseDouble(System.getProperty("benchmark.lookSeconds", "20"));
	private static final double FLY_SECONDS = Double.parseDouble(System.getProperty("benchmark.flySeconds", "30"));
	private static final double BUSY_SECONDS = Double.parseDouble(System.getProperty("benchmark.busySeconds", "20"));
	private static final double GIVE_UP_SECONDS = 180;
	private static final double HEIGHT = 140;
	private static final double FLY_SPEED = 30;
	/** Where the flight ends, so the land around the busy scene is there already. */
	private static final int BUSY_Z = (int) (FLY_SECONDS * FLY_SPEED);

	private enum Step { STARTING, TITLE, WORLD_LIST, CREATE_SCREEN, LOADING, FILLING, TELEPORTED, WARM_UP, LOOK, FLY, MEMORY, BUILD_BUSY, BUSY, DONE }

	private static final JsonObject RESULT = new JsonObject();
	private static Step step = Step.STARTING;
	private static long stepStart = System.nanoTime();
	private static long lastFrame;
	private static long openedScreen;
	private static long pressedCreate;
	private static long chunksSince;
	private static long collections;
	private static FrameTimes frames;
	private static double loadedShare;
	private static int loadedSamples;
	private static long nextLoadedSample;
	private static int frameSamples;
	private static int activeSamples;

	private Script() {}

	public static void frameDone(Minecraft minecraft) {
		long now = System.nanoTime();
		long frame = now - lastFrame;
		lastFrame = now;
		double inStep = (now - stepStart) / 1e9;
		if (inStep > GIVE_UP_SECONDS && step != Step.DONE) {
			RESULT.addProperty("error", "Gave up after " + (int) GIVE_UP_SECONDS + " s in step " + step);
			finish(minecraft);
			return;
		}
		switch (step) {
			case STARTING -> {
				if (Game.screen(minecraft) instanceof TitleScreen && !Game.hasOverlay(minecraft)) {
					long jvmStart = ManagementFactory.getRuntimeMXBean().getStartTime();
					RESULT.addProperty("startupSeconds", (System.currentTimeMillis() - jvmStart) / 1e3);
					next(Step.TITLE);
				}
			}
			case TITLE -> {
				// Every setup gets the same pause here, so left-over startup work does not leak into the world load.
				if (inStep < 3) return;
				next(Step.WORLD_LIST);
				Game.setScreen(minecraft, new SelectWorldScreen(Game.screen(minecraft)));
			}
			case WORLD_LIST -> {
				// About how long it takes to find the button that makes a new one, or the world to open.
				if (inStep < 2) return;
				if (OPEN_SAVED) {
					next(Step.LOADING);
					pressedCreate = System.nanoTime();
					minecraft.createWorldOpenFlows().openWorld("Old world", () -> {});
					return;
				}
				next(Step.CREATE_SCREEN);
				openedScreen = System.nanoTime();
				CreateWorldScreen.openFresh(minecraft, () -> {});
				stepStart = System.nanoTime();
			}
			case CREATE_SCREEN -> {
				if (!(Game.screen(minecraft) instanceof CreateWorldScreen screen)) return;
				WorldCreationUiState settings = screen.getUiState();
				if (!RESULT.has("createScreenSeconds")) {
					// This is the end of the first frame that shows the screen.
					RESULT.addProperty("createScreenSeconds", (now - openedScreen) / 1e9);
					settings.setName("Benchmark");
					settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
				}
				if (inStep < CREATE_WAIT) return;
				if (CHANGE_SEED) settings.setSeed(Long.toString(SEED));
				next(Step.LOADING);
				pressedCreate = System.nanoTime();
				((CreateWorldScreenAccess) screen).bench$pressCreate();
			}
			case LOADING -> {
				if (minecraft.level == null || minecraft.player == null || Game.screen(minecraft) != null) return;
				RESULT.addProperty("worldPlayableSeconds", (now - pressedCreate) / 1e9);
				RESULT.addProperty("chunksWhenPlayable", chunksLoaded(minecraft));
				RESULT.addProperty("chunksInView", chunksExpected(minecraft));
				if (!OPEN_SAVED && !rightWorld(minecraft)) {
					RESULT.addProperty("error", "The world does not have the settings that were picked");
					finish(minecraft);
					return;
				}
				next(Step.FILLING);
			}
			case FILLING -> {
				if (!viewFilled(minecraft, now)) return;
				RESULT.addProperty("worldAllChunksSeconds", (chunksSince - pressedCreate) / 1e9);
				RESULT.addProperty("worldFullViewSeconds", (now - pressedCreate) / 1e9);
				if (LOAD_ONLY) {
					finish(minecraft);
					return;
				}
				commands(minecraft, "gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false",
						"gamerule random_tick_speed 0", "time set noon", "weather clear", "gamemode spectator @a",
						"kill @e[type=!player]", "tp @a 0 " + (int) HEIGHT + " 0 0 20");
				next(Step.TELEPORTED);
			}
			case TELEPORTED -> {
				if (inStep < 2 || !viewFilled(minecraft, now)) return;
				place(minecraft, 0, 0);
				next(Step.WARM_UP);
			}
			case WARM_UP -> {
				place(minecraft, 0, inStep * 36);
				if (inStep < 15) return;
				startFrames(Step.LOOK);
			}
			case LOOK -> {
				record(minecraft, frame);
				place(minecraft, 0, inStep * 36);
				if (inStep < LOOK_SECONDS) return;
				endFrames("look");
				Game.screenshot(minecraft);
				place(minecraft, 0, 0);
				startFrames(Step.FLY);
			}
			case FLY -> {
				record(minecraft, frame);
				place(minecraft, inStep * FLY_SPEED, 0);
				if (inStep < FLY_SECONDS) return;
				endFrames("fly");
				next(Step.MEMORY);
			}
			case MEMORY -> {
				if (inStep < 5) return;
				Runtime runtime = Runtime.getRuntime();
				RESULT.addProperty("processMemoryMb", processMemoryMb());
				System.gc();
				RESULT.addProperty("liveMemoryMb", (runtime.totalMemory() - runtime.freeMemory()) / 1048576.0);
				// Last, so that the memory rows above are not about this scene.
				commands(minecraft, BusyScene.build(BUSY_Z).toArray(String[]::new));
				next(Step.BUILD_BUSY);
			}
			case BUILD_BUSY -> {
				BusyScene.place(minecraft, BUSY_Z, inStep);
				BusyScene.particles(minecraft, BUSY_Z);
				if (inStep < 15 || !viewFilled(minecraft, now)) return;
				RESULT.addProperty("busyEntitiesPercent", 100.0 * BusyScene.entities(minecraft) / BusyScene.ENTITIES);
				startFrames(Step.BUSY);
			}
			case BUSY -> {
				record(minecraft, frame);
				BusyScene.place(minecraft, BUSY_Z, inStep);
				BusyScene.particles(minecraft, BUSY_Z);
				if (inStep < BUSY_SECONDS) return;
				endFrames("busy");
				Game.screenshot(minecraft);
				finish(minecraft);
			}
			case DONE -> {}
		}
	}

	/** The seed that a new Create World screen starts with. The game picks a random one. */
	public static long seedOnScreen() {
		return CHANGE_SEED ? SEED + 1000 : SEED;
	}

	private static boolean rightWorld(Minecraft minecraft) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		return server.overworld().getSeed() == SEED && server.getWorldData().getLevelName().equals("Benchmark")
				&& server.getWorldData().getGameType() == GameType.CREATIVE && minecraft.gameMode.getPlayerMode() == GameType.CREATIVE;
	}

	private static void next(Step next) {
		LOGGER.info("{} -> {} after {} s", step, next, String.format(Locale.ROOT, "%.1f", (System.nanoTime() - stepStart) / 1e9));
		step = next;
		stepStart = System.nanoTime();
		chunksSince = 0;
	}

	private static void startFrames(Step next) {
		frames = new FrameTimes();
		loadedShare = 0;
		loadedSamples = 0;
		nextLoadedSample = Long.MIN_VALUE;
		frameSamples = 0;
		activeSamples = 0;
		collections = collectionMillis();
		next(next);
	}

	private static void record(Minecraft minecraft, long frame) {
		// The first frame of a phase includes work from before the phase.
		if (frameSamples++ > 0) frames.add(frame);
		if (minecraft.isWindowActive()) activeSamples++;
		// Counting takes long enough to lower a high FPS, so not in every frame.
		if (lastFrame < nextLoadedSample) return;
		nextLoadedSample = lastFrame + 100_000_000;
		loadedSamples++;
		loadedShare += (double) chunksLoaded(minecraft) / chunksExpected(minecraft);
	}

	private static void endFrames(String name) {
		JsonObject summary = frames.summary();
		summary.addProperty("averageChunksLoadedPercent", 100 * loadedShare / loadedSamples);
		summary.addProperty("windowActivePercent", 100.0 * activeSamples / frameSamples);
		summary.addProperty("garbageCollectorMs", collectionMillis() - collections);
		RESULT.add(name, summary);
	}

	static long collectionMillis() {
		long total = 0;
		for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) total += bean.getCollectionTime();
		return total;
	}

	/** Moves the camera along the route. The position depends only on time, so a faster setup does not get an easier route. */
	static void place(Minecraft minecraft, double z, double yaw) {
		float turn = (float) (yaw % 360);
		minecraft.player.setDeltaMovement(0, 0, 0);
		minecraft.player.snapTo(0.5, HEIGHT, z + 0.5, turn, 20);
		minecraft.player.setYHeadRot(turn);
	}

	private static void commands(Minecraft minecraft, String... commands) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		server.execute(() -> {
			for (String command : commands) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
		});
	}

	/**
	 * True once every chunk in the render distance has arrived and the game says it has drawn everything. It only has to say
	 * so once, because flowing water and other changing blocks keep asking for small redraws in a world that is complete.
	 * The short pause gives the last chunks time to join the drawing queue, so the answer cannot come too early.
	 */
	private static boolean viewFilled(Minecraft minecraft, long now) {
		if (chunksLoaded(minecraft) < chunksExpected(minecraft)) {
			chunksSince = 0;
			return false;
		}
		if (chunksSince == 0) chunksSince = now;
		return now - chunksSince >= 250_000_000L && minecraft.levelRenderer.hasRenderedAllSections();
	}

	static int chunksExpected(Minecraft minecraft) {
		return countChunks(minecraft, false);
	}

	static int chunksLoaded(Minecraft minecraft) {
		return countChunks(minecraft, true);
	}

	private static int countChunks(Minecraft minecraft, boolean onlyLoaded) {
		int distance = minecraft.options.renderDistance().get();
		int centerX = minecraft.player.getBlockX() >> 4;
		int centerZ = minecraft.player.getBlockZ() >> 4;
		int count = 0;
		for (int x = centerX - distance - 1; x <= centerX + distance + 1; x++) {
			for (int z = centerZ - distance - 1; z <= centerZ + distance + 1; z++) {
				if (!ChunkTrackingView.isInViewDistance(centerX, centerZ, distance, x, z)) continue;
				if (!onlyLoaded || minecraft.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null) count++;
			}
		}
		return count;
	}

	/** Memory the operating system says the game uses, or -1. */
	static double processMemoryMb() {
		String pid = Long.toString(ProcessHandle.current().pid());
		boolean windows = System.getProperty("os.name").startsWith("Windows");
		ProcessBuilder builder = windows
				? new ProcessBuilder("powershell", "-NoProfile", "-Command", "[long]((Get-Process -Id " + pid + ").WorkingSet64/1024)")
				: new ProcessBuilder("ps", "-o", "rss=", "-p", pid);
		try {
			Process process = builder.redirectErrorStream(true).start();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
				return Long.parseLong(reader.readLine().trim()) / 1024.0;
			}
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not read process memory", e);
			return -1;
		}
	}

	private static void finish(Minecraft minecraft) {
		step = Step.DONE;
		RESULT.addProperty("createWaitSeconds", CREATE_WAIT);
		RESULT.addProperty("changedSeed", CHANGE_SEED);
		RESULT.addProperty("graphics", Game.graphics());
		RESULT.addProperty("width", minecraft.getWindow().getWidth());
		RESULT.addProperty("height", minecraft.getWindow().getHeight());
		RESULT.addProperty("renderDistance", minecraft.options.renderDistance().get());
		RESULT.addProperty("java", System.getProperty("java.vm.version"));
		RESULT.addProperty("maxHeapMb", Runtime.getRuntime().maxMemory() / 1048576);
		RESULT.addProperty("seed", SEED);
		JsonArray mods = new JsonArray();
		FabricLoader.getInstance().getAllMods().stream()
				.filter(mod -> mod.getContainingMod().isEmpty())
				.map(mod -> mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString())
				.sorted().forEach(mods::add);
		RESULT.add("mods", mods);
		try {
			Files.writeString(Path.of(System.getProperty("benchmark.out", "benchmark.json")),
					new GsonBuilder().setPrettyPrinting().create().toJson(RESULT));
		} catch (IOException e) {
			LOGGER.error("Could not save the result", e);
		}
		LOGGER.info("Finished");
		minecraft.stop();
	}
}
