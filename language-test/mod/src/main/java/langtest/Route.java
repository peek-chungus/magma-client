package langtest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import langtest.mixin.CreateWorldScreenAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * The whole run, one step at a time from the end of each frame: make a new world, wait for the view to fill in, turn around to warm up,
 * save four views and the land, then measure the client at the same four views and while it turns around once. Everything is measured
 * with the complete picture and with nothing but the land.
 */
public final class Route {
	private static final Logger LOGGER = LoggerFactory.getLogger("language-test");
	public static final long SEED = Long.getLong("benchmark.seed", 0);
	/** Where the land goes. Without it, only the views are saved, for a run in another window size. */
	private static final Path LAND = folder("languagetest.land"), VIEWS = folder("languagetest.views");
	private static final double SECONDS = Double.parseDouble(System.getProperty("languagetest.seconds", "3"));
	private static final double WARM_UP = Double.parseDouble(System.getProperty("languagetest.warmUp", "15"));
	private static final double HEIGHT = 140, TURN = 36, TURN_SECONDS = 10, SETTLE = 0.5, GIVE_UP_SECONDS = 240;
	private static final float PITCH = 20;
	private static final int YAWS = 4;

	private enum Step { STARTING, TITLE, WORLD_LIST, CREATE_SCREEN, LOADING, FILLING, TELEPORTED, WARM_UP, SAVE, STILL, TURN, LAND_CLOCK, DONE }

	/** What is drawn while something is measured. */
	private enum Kind { FULL, LAND }

	/** Leaves out the sky, clouds, weather, mobs, particles and everything in front. */
	public static boolean onlyLand;
	public static boolean steadyLight;

	private static final JsonObject RESULT = new JsonObject();
	private static final Meter METER = new Meter();
	private static Step step = Step.STARTING;
	private static long stepStart = System.nanoTime(), lastFrame, chunksSince;
	private static int view;
	private static Kind kind;
	private static boolean measuring, saved;

	private Route() {}

	private static Path folder(String name) {
		String value = System.getProperty(name);
		return value == null ? null : Path.of(value);
	}

	public static void frameDone(Minecraft minecraft) {
		long now = System.nanoTime(), frame = now - lastFrame;
		lastFrame = now;
		double inStep = (now - stepStart) / 1e9;
		if (inStep > GIVE_UP_SECONDS && step != Step.DONE) {
			RESULT.addProperty("error", "Gave up after " + (int) GIVE_UP_SECONDS + " s in step " + step);
			finish(minecraft);
			return;
		}
		try {
			run(minecraft, now, frame, inStep);
		} catch (IOException | RuntimeException e) {
			LOGGER.error("Stopped", e);
			RESULT.addProperty("error", e.toString());
			finish(minecraft);
		}
	}

	private static void run(Minecraft minecraft, long now, long frame, double inStep) throws IOException {
		switch (step) {
			case STARTING -> {
				if (!(minecraft.screen instanceof TitleScreen) || minecraft.getOverlay() != null) return;
				// New land comes into the picture little by little, which would be half done in the saved views.
				minecraft.options.chunkSectionFadeInTime().set(0.0);
				next(Step.TITLE);
			}
			case TITLE -> {
				if (inStep < 3) return;
				next(Step.WORLD_LIST);
				minecraft.setScreen(new SelectWorldScreen(minecraft.screen));
			}
			case WORLD_LIST -> {
				if (inStep < 2) return;
				next(Step.CREATE_SCREEN);
				CreateWorldScreen.openFresh(minecraft, () -> {});
			}
			case CREATE_SCREEN -> {
				if (!(minecraft.screen instanceof CreateWorldScreen screen)) return;
				screen.getUiState().setName("Benchmark");
				screen.getUiState().setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
				next(Step.LOADING);
				((CreateWorldScreenAccess) screen).langtest$pressCreate();
			}
			case LOADING -> {
				if (minecraft.level != null && minecraft.player != null && minecraft.screen == null) next(Step.FILLING);
			}
			case FILLING -> {
				if (!viewFilled(minecraft, now)) return;
				// The same world and place as in the benchmark.
				commands(minecraft, "gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false",
						"gamerule random_tick_speed 0", "time set noon", "weather clear", "gamemode spectator @a",
						"kill @e[type=!player]", "tp @a 0 " + (int) HEIGHT + " 0 0 " + (int) PITCH);
				next(Step.TELEPORTED);
			}
			case TELEPORTED -> {
				if (inStep < 2 || !viewFilled(minecraft, now)) return;
				next(Step.WARM_UP);
			}
			case WARM_UP -> {
				// The client only makes faces for land that was in view, so this has to go all the way around. Water stops flowing meanwhile.
				place(minecraft, inStep * TURN);
				Kind wanted = inStep < WARM_UP / 2 ? Kind.FULL : Kind.LAND;
				if (kind != wanted) show(minecraft, wanted);
				if (inStep < WARM_UP) return;
				// Lava and water keep moving otherwise, and the four pictures would need four textures.
				commands(minecraft, "tick freeze");
				steadyLight = true;
				view = 0;
				next(Step.SAVE);
			}
			case SAVE -> save(minecraft, inStep);
			case STILL -> {
				double yaw = view * 360.0 / YAWS;
				place(minecraft, yaw);
				if (!measure(minecraft, frame, inStep, SECONDS, "yaw " + (int) yaw)) return;
				next(Step.STILL);
				if (kind == Kind.FULL) show(minecraft, Kind.LAND);
				else {
					show(minecraft, Kind.FULL);
					if (++view == YAWS) next(Step.TURN);
				}
			}
			case TURN -> {
				place(minecraft, inStep * TURN);
				if (!measure(minecraft, frame, inStep, TURN_SECONDS, "turning")) return;
				if (kind == Kind.FULL) {
					show(minecraft, Kind.LAND);
					next(Step.TURN);
				} else {
					show(minecraft, Kind.FULL);
					CardClock.aroundLand = true;
					view = 0;
					next(Step.LAND_CLOCK);
				}
			}
			case LAND_CLOCK -> {
				// How much of the complete picture's time on the card is land.
				double yaw = view * 360.0 / YAWS;
				place(minecraft, yaw);
				if (!measure(minecraft, frame, inStep, 1, "land clock, yaw " + (int) yaw)) return;
				next(Step.LAND_CLOCK);
				if (++view == YAWS) finish(minecraft);
			}
			case DONE -> {}
		}
	}

	private static void save(Minecraft minecraft, double inStep) throws IOException {
		place(minecraft, view * 360.0 / YAWS);
		if (inStep < 1 || !Saver.watching() && !saved && !minecraft.levelRenderer.hasRenderedAllSections()) return;
		if (!Saver.watching() && !saved) {
			Saver.watch(view * 360F / YAWS, PITCH);
			Saver.picture(VIEWS.resolve("client-" + size(minecraft) + "-view" + view + ".png"));
			return;
		}
		if (!saved) {
			array("views").add(Saver.keep());
			saved = true;
		}
		if (!Saver.pictureTaken()) return;
		saved = false;
		if (++view < YAWS) {
			next(Step.SAVE);
			return;
		}
		Saver.views(VIEWS);
		if (LAND != null) RESULT.add("saved", Saver.land(LAND));
		commands(minecraft, "tick unfreeze");
		steadyLight = false;
		view = 0;
		show(minecraft, Kind.FULL);
		next(Step.STILL);
	}

	/** True when the time is over. The start of a step doesn't count, because our client makes a more exact list when nothing moves for a moment. */
	private static boolean measure(Minecraft minecraft, long frame, double inStep, double seconds, String name) {
		if (measuring) METER.frame(frame, minecraft.isWindowActive());
		else if (inStep >= SETTLE) {
			measuring = true;
			METER.start();
		}
		if (!measuring || METER.seconds() < seconds) return false;
		measuring = false;
		JsonObject json = METER.stop();
		json.addProperty("name", name);
		json.addProperty("picture", kind == Kind.FULL ? "complete" : "only land");
		array("measured").add(json);
		return true;
	}

	private static JsonArray array(String name) {
		if (!RESULT.has(name)) RESULT.add(name, new JsonArray());
		return RESULT.getAsJsonArray(name);
	}

	private static void show(Minecraft minecraft, Kind what) {
		kind = what;
		onlyLand = what == Kind.LAND;
		minecraft.options.hideGui = onlyLand;
	}

	private static void next(Step next) {
		LOGGER.info("{} -> {} after {} s", step, next, String.format(Locale.ROOT, "%.1f", (System.nanoTime() - stepStart) / 1e9));
		step = next;
		stepStart = System.nanoTime();
		chunksSince = 0;
	}

	private static void place(Minecraft minecraft, double yaw) {
		float turn = (float) (yaw % 360);
		minecraft.player.setDeltaMovement(0, 0, 0);
		minecraft.player.snapTo(0.5, HEIGHT, 0.5, turn, PITCH);
		minecraft.player.setYHeadRot(turn);
	}

	private static void commands(Minecraft minecraft, String... commands) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		server.execute(() -> {
			for (String command : commands) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
		});
	}

	/** True once every chunk in the view distance has arrived and the game says that it has drawn everything. */
	private static boolean viewFilled(Minecraft minecraft, long now) {
		int distance = minecraft.options.renderDistance().get(), centerX = minecraft.player.getBlockX() >> 4, centerZ = minecraft.player.getBlockZ() >> 4;
		for (int x = centerX - distance - 1; x <= centerX + distance + 1; x++) {
			for (int z = centerZ - distance - 1; z <= centerZ + distance + 1; z++) {
				if (ChunkTrackingView.isInViewDistance(centerX, centerZ, distance, x, z) && minecraft.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) == null) {
					chunksSince = 0;
					return false;
				}
			}
		}
		if (chunksSince == 0) chunksSince = now;
		return now - chunksSince >= 250_000_000L && minecraft.levelRenderer.hasRenderedAllSections();
	}

	private static String size(Minecraft minecraft) {
		return minecraft.getWindow().getWidth() + "x" + minecraft.getWindow().getHeight();
	}

	private static void finish(Minecraft minecraft) {
		step = Step.DONE;
		RESULT.addProperty("graphics", RenderSystem.getDevice().getBackendName() + ", " + RenderSystem.getDevice().getRenderer());
		RESULT.addProperty("size", size(minecraft));
		RESULT.addProperty("renderDistance", minecraft.options.renderDistance().get());
		RESULT.addProperty("java", System.getProperty("java.vm.version"));
		RESULT.addProperty("seed", SEED);
		try {
			Files.writeString(Path.of(System.getProperty("benchmark.out", "language-test.json")), new GsonBuilder().setPrettyPrinting().create().toJson(RESULT));
		} catch (IOException e) {
			LOGGER.error("Could not save the result", e);
		}
		LOGGER.info("Finished");
		minecraft.stop();
	}
}
