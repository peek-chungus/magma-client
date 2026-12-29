package dev.pneumono.client;

import dev.pneumono.client.platform.Game;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.pneumono.core.FrameStats;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Spins the camera at a fixed speed with the FPS limit off, and saves the result. Singleplayer only. */
public final class Benchmark {
	private static final long WARM_UP = 5_000_000_000L;
	private static final long LENGTH = 30_000_000_000L;
	/** Takes 3 MB, so only from the first benchmark on. */
	private static FrameStats stats;
	private static boolean running;
	private static long start;
	private static float startYaw;
	private static float yaw;
	private static int oldLimit;
	private static boolean oldVsync;

	private Benchmark() {}

	public static boolean running() {
		return running;
	}

	/** Returns why it cannot start, or null when it did. */
	public static String start(Minecraft minecraft) {
		if (running) return "A benchmark is already running";
		if (minecraft.player == null || !minecraft.hasSingleplayerServer()) return "The benchmark only runs in singleplayer";
		stats = new FrameStats(200_000);
		oldLimit = minecraft.options.framerateLimit().get();
		oldVsync = minecraft.options.enableVsync().get();
		minecraft.options.framerateLimit().set(260);
		minecraft.options.enableVsync().set(false);
		startYaw = yaw = minecraft.player.getYRot();
		start = System.nanoTime();
		running = true;
		PneumonoClient.LOGGER.info("Benchmark running for {} seconds", (WARM_UP + LENGTH) / 1_000_000_000L);
		return null;
	}

	static void onFrame(long now, long frame) {
		if (!running) return;
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || Game.screen() != null) return;
		long elapsed = now - start;
		yaw = startYaw + (float) (elapsed / 1e9 * 36);
		if (elapsed > WARM_UP) stats.record(frame);
	}

	/** Where the camera looks instead of where the player looks. The player never turns, so nothing has to be turned back. */
	public static float yaw(float normal) {
		return running ? yaw : normal;
	}

	public static float pitch(float normal) {
		return running ? 10 : normal;
	}

	static void tick(Minecraft minecraft) {
		if (!running) return;
		boolean interrupted = minecraft.player == null || Game.screen() != null;
		long left = WARM_UP + LENGTH - (System.nanoTime() - start);
		if (!interrupted && left > 0) {
			Game.showStatus("Benchmark: " + (left / 1_000_000_000L + 1) + " s left. Press Esc to stop it");
			return;
		}
		stop(minecraft);
		Game.showStatus("");
		if (interrupted) {
			say("Benchmark stopped early, so nothing was saved");
			return;
		}
		FrameStats.Summary result = stats.summarize();
		say(String.format(Locale.ROOT, "Benchmark: %.0f FPS average, %.0f FPS 1%% low, slowest frame %.1f ms",
				result.averageFps(), result.onePercentLow(), result.worstFrameMs()));
		try {
			Path file = save(minecraft, result);
			say("Saved to " + file);
		} catch (IOException e) {
			PneumonoClient.LOGGER.error("Could not save benchmark", e);
			say("Could not save the benchmark: " + e.getMessage());
		}
	}

	/** Brings the player's options back, also in options.txt, which the game may have saved during the benchmark. */
	static void stop(Minecraft minecraft) {
		if (!running) return;
		running = false;
		minecraft.options.framerateLimit().set(oldLimit);
		minecraft.options.enableVsync().set(oldVsync);
		minecraft.options.save();
	}

	private static Path save(Minecraft minecraft, FrameStats.Summary result) throws IOException {
		JsonObject json = new JsonObject();
		json.addProperty("mode", PneumonoClient.BASELINE ? "baseline" : "client");
		json.addProperty("averageFps", result.averageFps());
		json.addProperty("onePercentLowFps", result.onePercentLow());
		json.addProperty("slowestFrameMs", result.worstFrameMs());
		json.addProperty("frames", result.frames());
		json.addProperty("renderDistance", minecraft.options.getEffectiveRenderDistance());
		json.addProperty("width", minecraft.getWindow().getWidth());
		json.addProperty("height", minecraft.getWindow().getHeight());
		json.addProperty("sodium", FabricLoader.getInstance().isModLoaded("sodium"));
		json.addProperty("shaders", Modules.SHADERS.running());
		json.addProperty("lastWorldLoadSeconds", WorldLoadTimer.lastSeconds());
		json.addProperty("os", System.getProperty("os.name"));
		json.addProperty("java", System.getProperty("java.version"));
		Path dir = Files.createDirectories(FabricLoader.getInstance().getGameDir().resolve("pneumono-benchmarks"));
		Path file = dir.resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".json");
		Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(json));
		return file;
	}

	private static void say(String text) {
		PneumonoClient.LOGGER.info(text);
		Game.showMessage(text);
	}
}
