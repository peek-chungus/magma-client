package bench;

import bench.mixin.CreateWorldScreenAccess;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.management.ObjectName;
import java.io.IOException;
import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Squeezes hours of play into many equal rounds, to find memory that is never given back, stutter that gets worse, and crashes.
 * Every round visits the same saved world and measures the same view there, then plays a new world: flying over new land,
 * dying, the Nether and the End. In between it opens every screen and resizes the window. Memory is read at the title screen
 * at the end of each round, when nothing of the worlds should be left.
 * The script runs on its own thread and hands each step to the game, which runs it between two frames.
 */
public final class LongPlay {
	public static final int ROUNDS = Integer.getInteger("benchmark.longPlay", 0);
	private static final Logger LOGGER = LoggerFactory.getLogger("client-benchmark");
	private static final Path OUT = Path.of(System.getProperty("benchmark.out", "benchmark.json"));
	private static final int FLY_SECONDS = Integer.getInteger("benchmark.longPlayFly", 40);
	private static final String HOME = "Home";
	/** Optional address of a server without account checks. Every round joins and leaves it a few times. */
	private static final String SERVER = System.getProperty("benchmark.longPlayServer");
	/** Repeats one kind of step at a time and reads the memory after each, to find out which one leaks. */
	private static final boolean PROBE = Boolean.getBoolean("benchmark.longPlayProbe");
	private static final String[] CLIENT_SCREENS = {"MenuScreen", "HudEditorScreen", "HudPresetScreen", "FogEditorScreen", "TuneScreen"};
	private static final int[][] SIZES = {{854, 480}, {1600, 900}, {640, 700}, {1920, 1080}, {400, 300}};

	private static final ConcurrentLinkedQueue<FutureTask<?>> STEPS = new ConcurrentLinkedQueue<>();
	private static final JsonObject RESULT = new JsonObject();
	private static final JsonArray RESULTS = new JsonArray();
	/** Things that belong to a world or a screen and must be gone after leaving it, by kind. */
	private static final Map<String, List<WeakReference<Object>>> SEEN = new TreeMap<>();
	private static final IdentityHashMap<Object, Boolean> LAST = new IdentityHashMap<>();
	private static Minecraft minecraft;
	/** The window size the test started with, which it always comes back to. */
	private static int width;
	private static int height;
	private static Thread script;
	private static volatile FrameTimes frames;
	private static long lastFrame;

	private LongPlay() {}

	public static void frameDone(Minecraft game) {
		long now = System.nanoTime();
		FrameTimes recording = frames;
		if (recording != null) recording.add(now - lastFrame);
		lastFrame = now;
		if (RealPlay.ON) RealPlay.frameDone(game, now);
		else watch(game);
		FutureTask<?> step = STEPS.poll();
		if (step != null) step.run();
		if (script == null) {
			minecraft = game;
			script = Thread.ofPlatform().daemon().name("long play").start(RealPlay.ON ? RealPlay::play : LongPlay::play);
		}
	}

	private static void watch(Minecraft game) {
		LAST.keySet().removeIf(o -> o != game.level && o != game.player && o != game.getSingleplayerServer() && o != Game.screen(game));
		note("client worlds", game.level);
		note("players", game.player);
		note("servers", game.getSingleplayerServer());
		note("screens", Game.screen(game));
	}

	private static void note(String kind, Object thing) {
		if (thing == null || LAST.put(thing, true) != null) return;
		synchronized (SEEN) {
			SEEN.computeIfAbsent(kind, k -> new ArrayList<>()).add(new WeakReference<>(thing));
		}
	}

	private static void play() {
		try {
			waitFor("the title screen", 180, m -> atTitle(m));
			width = minecraft.getWindow().getScreenWidth();
			height = minecraft.getWindow().getScreenHeight();
			everythingOn();
			if (PROBE) probe();
			for (int round = 1; round <= ROUNDS && !PROBE; round++) {
				JsonObject result = new JsonObject();
				result.addProperty("round", round);
				long start = System.nanoTime();
				screens(false);
				home(round == 1, result);
				newWorld(round, result);
				if (SERVER != null) for (int i = 0; i < 4; i++) server();
				pause(2);
				memory(result, round);
				result.addProperty("roundSeconds", (System.nanoTime() - start) / 1e9);
				RESULTS.add(result);
				LOGGER.info("Round {} of {}: {}", round, ROUNDS, result);
				save();
			}
			RESULT.addProperty("finished", true);
		} catch (Throwable t) {
			LOGGER.error("Long play stopped", t);
			RESULT.addProperty("error", t.toString());
		}
		try {
			save();
			game(m -> {
				m.stop();
				return null;
			});
		} catch (Exception e) {
			LOGGER.error("Could not finish", e);
		}
	}

	private interface Part {
		void run() throws Exception;
	}

	private static void probe() throws Exception {
		home(true, new JsonObject());
		for (int pass = 1; pass <= 2; pass++) {
			part(pass, "nothing, 20 s", 1, () -> pause(20));
			part(pass, "resize at the title screen", 40, LongPlay::resizeTwice);
			part(pass, "open and leave a world", 5, () -> {
				open();
				pause(5);
				leave();
			});
			open();
			part(pass, "resize in a world", 40, LongPlay::resizeTwice);
			part(pass, "die", 5, LongPlay::die);
			part(pass, "change dimension", 5, () -> {
				travel("the_nether", 90, 3);
				travel("overworld", 140, 3);
			});
			part(pass, "fly", 1, () -> {
				commands("gamemode spectator @a");
				fly(40);
			});
			leave();
			part(pass, "screens and resizes at the title screen", 2, () -> screens(false));
		}
	}

	private static void part(int pass, String name, int times, Part part) throws Exception {
		JsonObject before = new JsonObject();
		JsonObject after = new JsonObject();
		memory(before, 1);
		for (int i = 0; i < times; i++) part.run();
		pause(2);
		memory(after, 1);
		String key = "processMemoryMb";
		after.addProperty("part", name);
		after.addProperty("round", pass);
		after.addProperty("times", times);
		after.addProperty("grewMb", after.get(key).getAsDouble() - before.get(key).getAsDouble());
		RESULTS.add(after);
		LOGGER.info("Probe {} {} x{}: {} MB to {} MB, heap {} MB", pass, name, times, before.get(key), after.get(key), after.get("liveMemoryMb"));
		save();
	}

	private static void resizeTwice() throws Exception {
		resize(960, 540);
		resize(width, height);
	}

	private static void open() throws Exception {
		game(m -> {
			m.createWorldOpenFlows().openWorld(HOME, () -> LOGGER.error("Could not open the saved world"));
			return null;
		});
		waitPlaying();
	}

	private static void travel(String dimension, int y, double seconds) throws Exception {
		Object old = game(m -> m.level);
		commands("gamemode spectator @a", "execute in minecraft:" + dimension + " run tp @a 0 " + y + " 0 0 20");
		waitFor("the dimension " + dimension, 120, m -> m.level != null && m.level != old && Game.screen(m) == null);
		fly(seconds);
	}

	/** The world every round comes back to. The view and the camera are the same each time, so the frame times can be compared. */
	private static void home(boolean first, JsonObject result) throws Exception {
		long start = System.nanoTime();
		if (first) {
			create(HOME, "1");
			waitPlaying();
		} else {
			open();
		}
		result.addProperty("openWorldSeconds", (System.nanoTime() - start) / 1e9);
		commands("gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule random_tick_speed 0",
				"time set noon", "weather clear", "gamemode spectator @a", "kill @e[type=!player]", "tp @a 0 140 0 0 20");
		pause(2);
		waitFor("the view", 180, m -> Script.chunksLoaded(m) == Script.chunksExpected(m));
		pause(5);
		turn(5);
		long collections = Script.collectionMillis();
		frames = new FrameTimes();
		turn(15);
		JsonObject look = stopRecording();
		look.addProperty("garbageCollectorMs", Script.collectionMillis() - collections);
		result.add("look", look);
		// The creative inventory only works in creative.
		commands("gamemode creative @a");
		waitFor("creative mode", 30, m -> m.player.hasInfiniteMaterials());
		screens(true);
		for (int[] size : SIZES) {
			resize(size[0], size[1]);
			game(m -> {
				Game.setScreen(m, new PauseScreen(true));
				return null;
			});
			pause(0.3);
			closeScreen();
		}
		resize(width, height);
		leave();
	}

	/** Between two frames, because the game would otherwise add one while they are being counted. */
	private static JsonObject stopRecording() throws Exception {
		return game(m -> {
			JsonObject summary = frames.summary();
			frames = null;
			return summary;
		});
	}

	private static void newWorld(int round, JsonObject result) throws Exception {
		String name = "Trip" + round;
		create(name, Integer.toString(1000 + round));
		waitPlaying();
		commands("gamerule keep_inventory true", "gamemode spectator @a", "tp @a 0 140 0 0 20");
		pause(1);
		frames = new FrameTimes();
		fly(FLY_SECONDS);
		result.add("fly", stopRecording());
		for (int i = 0; i < 3; i++) die();
		for (String dimension : List.of("the_nether", "the_end", "overworld")) travel(dimension, dimension.equals("the_nether") ? 90 : 140, 8);
		game(m -> {
			Game.screenshot(m);
			return null;
		});
		leave();
		delete(name);
	}

	private static void server() throws Exception {
		game(m -> {
			ConnectScreen.startConnecting(new TitleScreen(), m, ServerAddress.parseString(SERVER), new ServerData("Test", SERVER, ServerData.Type.OTHER), false, null);
			return null;
		});
		waitPlaying();
		pause(5);
		leave();
	}

	private static void die() throws Exception {
		commands("gamemode survival @a", "kill @a");
		waitFor("the death screen", 60, m -> Game.screen(m) instanceof DeathScreen);
		pause(1.5);
		Object old = game(m -> m.player);
		game(m -> {
			m.player.respawn();
			return null;
		});
		waitFor("the respawn", 60, m -> m.player != null && m.player != old && Game.screen(m) == null);
		pause(1);
	}

	/** Every screen that can be opened from here, twice: first as it opens, then after a resize while it is open. */
	private static void screens(boolean inWorld) throws Exception {
		List<Callable<Screen>> all = new ArrayList<>();
		Minecraft m = minecraft;
		if (inWorld) {
			all.add(() -> new PauseScreen(true));
			all.add(() -> new ChatScreen("", false));
			all.add(() -> new InventoryScreen(m.player));
			all.add(() -> new CreativeModeInventoryScreen(m.player, m.player.connection.enabledFeatures(), true));
			all.add(() -> new StatsScreen(null, m.player.getStats()));
			all.add(() -> new AdvancementsScreen(m.player.connection.getAdvancements()));
		} else {
			all.add(() -> new SelectWorldScreen(Game.screen(m)));
			all.add(() -> new JoinMultiplayerScreen(Game.screen(m)));
		}
		all.add(() -> new OptionsScreen(Game.screen(m), m.options));
		all.add(() -> new VideoSettingsScreen(Game.screen(m), m, m.options));
		all.add(() -> new KeyBindsScreen(Game.screen(m), m.options));
		all.add(() -> new SoundOptionsScreen(Game.screen(m), m.options));
		all.add(() -> new LanguageSelectScreen(Game.screen(m), m.options, m.getLanguageManager()));
		for (String name : CLIENT_SCREENS) {
			if (name.equals("FogEditorScreen") && !inWorld) continue;
			Constructor<?> constructor;
			try {
				constructor = Class.forName("dev.pneumono.client.gui." + name).getConstructor(Screen.class);
			} catch (ClassNotFoundException e) {
				continue;
			}
			all.add(() -> (Screen) constructor.newInstance(Game.screen(m)));
		}
		for (int pass = 0; pass < 3; pass++) {
			for (Callable<Screen> screen : all) {
				game(x -> {
					Game.setScreen(x, screen.call());
					return null;
				});
				pause(0.15);
				if (pass == 1) {
					resize(960, 540);
					resize(width, height);
				}
				closeScreen();
				if (!inWorld) waitFor("the title screen", 30, LongPlay::atTitle);
			}
		}
	}

	private static void closeScreen() throws Exception {
		game(m -> {
			Game.setScreen(m, m.level == null ? new TitleScreen() : null);
			return null;
		});
		pause(0.05);
	}

	static void resize(int width, int height) throws Exception {
		game(m -> {
			m.getWindow().setWindowed(width, height);
			return null;
		});
		pause(0.3);
	}

	static void create(String name, String seed) throws Exception {
		game(m -> {
			CreateWorldScreen.openFresh(m, () -> {});
			return null;
		});
		waitFor("the Create World screen", 60, m -> Game.screen(m) instanceof CreateWorldScreen);
		pause(0.5);
		game(m -> {
			CreateWorldScreen screen = (CreateWorldScreen) Game.screen(m);
			WorldCreationUiState settings = screen.getUiState();
			settings.setName(name);
			settings.setSeed(seed);
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			((CreateWorldScreenAccess) screen).bench$pressCreate();
			return null;
		});
	}

	static void waitPlaying() throws Exception {
		waitFor("the world", 180, m -> m.level != null && m.player != null && Game.screen(m) == null);
	}

	private static void leave() throws Exception {
		game(m -> {
			m.disconnectFromWorld(Component.literal("Leaving"));
			return null;
		});
		waitFor("the title screen", 120, m -> m.level == null && m.getSingleplayerServer() == null && !Game.hasOverlay(m));
		closeScreen();
		waitFor("the title screen", 30, LongPlay::atTitle);
	}

	static boolean atTitle(Minecraft m) {
		return m.level == null && Game.screen(m) instanceof TitleScreen && !Game.hasOverlay(m);
	}

	private static void turn(double seconds) throws Exception {
		long start = System.nanoTime();
		for (double t = 0; t < seconds; t = (System.nanoTime() - start) / 1e9) {
			double yaw = t * 36;
			game(m -> {
				Script.place(m, 0, yaw);
				return null;
			});
		}
	}

	private static void fly(double seconds) throws Exception {
		long start = System.nanoTime();
		double height = game(m -> m.player.getY());
		for (double t = 0; t < seconds; t = (System.nanoTime() - start) / 1e9) {
			double z = t * 30;
			game(m -> {
				m.player.setDeltaMovement(0, 0, 0);
				m.player.snapTo(0.5, height, z + 0.5, 0, 20);
				return null;
			});
		}
	}

	/** Our client only: every feature on, because a leak hides in what is switched off. */
	private static void everythingOn() throws Exception {
		Class<?> modules;
		try {
			modules = Class.forName("dev.pneumono.client.Modules");
		} catch (ClassNotFoundException e) {
			return;
		}
		if (Boolean.getBoolean("benchmark.longPlayDefaults")) return;
		for (Object module : (List<?>) modules.getField("ALL").get(null)) {
			Object enabled = module.getClass().getField("enabled").get(module);
			enabled.getClass().getMethod("set", Object.class).invoke(enabled, true);
		}
	}

	private static void memory(JsonObject result, int round) throws Exception {
		for (int i = 0; i < 3; i++) {
			System.gc();
			Thread.sleep(700);
		}
		Runtime runtime = Runtime.getRuntime();
		double mb = 1048576;
		result.addProperty("liveMemoryMb", (runtime.totalMemory() - runtime.freeMemory()) / mb);
		result.addProperty("processMemoryMb", Script.processMemoryMb());
		result.addProperty("nonHeapMb", ManagementFactory.getMemoryMXBean().getNonHeapMemoryUsage().getUsed() / mb);
		for (BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class)) {
			if (pool.getName().equals("direct")) result.addProperty("directBuffersMb", pool.getMemoryUsed() / mb);
		}
		result.addProperty("threads", ManagementFactory.getThreadMXBean().getThreadCount());
		result.addProperty("classes", ManagementFactory.getClassLoadingMXBean().getLoadedClassCount());
		JsonObject alive = new JsonObject();
		synchronized (SEEN) {
			SEEN.forEach((kind, list) -> {
				list.removeIf(reference -> reference.get() == null);
				alive.addProperty(kind, list.size());
			});
		}
		result.add("stillThere", alive);
		if (!PROBE && (round % 4 == 2 || round == ROUNDS)) {
			String text = (String) ManagementFactory.getPlatformMBeanServer().invoke(new ObjectName("com.sun.management:type=DiagnosticCommand"),
					"gcClassHistogram", new Object[] {new String[0]}, new String[] {String[].class.getName()});
			Files.writeString(Path.of(OUT.toString().replaceAll("\\.json$", "") + "-objects-round" + round + ".txt"), text);
		}
		if (!PROBE && round == ROUNDS && Boolean.getBoolean("benchmark.longPlayDump")) {
			ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class)
					.dumpHeap(OUT.toString().replaceAll("\\.json$", "") + ".hprof", true);
		}
	}

	private static void save() throws IOException {
		RESULT.addProperty("rounds", ROUNDS);
		if (!RESULT.has("mods")) {
			JsonArray mods = new JsonArray();
			FabricLoader.getInstance().getAllMods().stream().filter(mod -> mod.getContainingMod().isEmpty())
					.map(mod -> mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString()).sorted().forEach(mods::add);
			RESULT.add("mods", mods);
			RESULT.addProperty("java", System.getProperty("java.vm.version"));
			RESULT.addProperty("maxHeapMb", Runtime.getRuntime().maxMemory() / 1048576);
		}
		RESULT.add("longPlay", RESULTS);
		Files.writeString(OUT, new GsonBuilder().setPrettyPrinting().create().toJson(RESULT));
	}

	private static void delete(String world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("saves").resolve(world);
		if (!Files.isDirectory(dir)) return;
		try (Stream<Path> files = Files.walk(dir)) {
			for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
		} catch (IOException e) {
			LOGGER.warn("Could not delete an old test world, so it stays until the next run", e);
		}
	}

	static void commands(String... commands) throws Exception {
		game(m -> {
			IntegratedServer server = m.getSingleplayerServer();
			server.execute(() -> {
				for (String command : commands) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
			});
			return null;
		});
	}

	static void pause(double seconds) throws InterruptedException {
		Thread.sleep((long) (seconds * 1000));
	}

	interface Step<T> {
		T run(Minecraft minecraft) throws Exception;
	}

	/** Runs a step in the game, between two frames, and waits for it. */
	static <T> T game(Step<T> step) throws Exception {
		FutureTask<T> task = new FutureTask<>(() -> step.run(minecraft));
		STEPS.add(task);
		try {
			return task.get();
		} catch (ExecutionException e) {
			throw e.getCause() instanceof Exception cause ? cause : e;
		}
	}

	static void waitFor(String what, double seconds, Predicate<Minecraft> ready) throws Exception {
		long end = System.nanoTime() + (long) (seconds * 1e9);
		while (!game(ready::test)) {
			if (System.nanoTime() > end) throw new IllegalStateException("Gave up waiting for " + what + " with screen " + game(m -> Game.screen(m)));
			Thread.sleep(20);
		}
	}
}
