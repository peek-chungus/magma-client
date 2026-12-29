package bench;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Plays like a person: in survival, on the ground, with the hand, the hotbar and everything else on the screen, and animals around.
 * Measures the sky, the land and a base, once in each window size. Meant for comparing whole install packs with each other.
 */
public final class RealPlay {
	/** "prepare" only starts the game once, so that it writes the settings a new player gets. */
	private static final String MODE = System.getProperty("benchmark.realPlay", "");
	public static final boolean ON = !MODE.isEmpty();
	private static final Logger LOGGER = LoggerFactory.getLogger("client-benchmark");
	private static final Path OUT = Path.of(System.getProperty("benchmark.out", "benchmark.json"));
	private static final String[] SIZES = System.getProperty("benchmark.realPlaySizes", "2560x1440,854x480").split(",");
	private static final double SECONDS = Double.parseDouble(System.getProperty("benchmark.realPlaySeconds", "10"));
	private static final double WARM_UP = Double.parseDouble(System.getProperty("benchmark.realPlayWarmUp", "20"));
	private static final int BASE_Z = 48;
	private static final String AT_BASE = "execute at @e[type=marker,tag=base,limit=1] run ";
	private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

	/** Degrees per second the camera turns, or 0 to stand still. */
	private enum Scene {
		SKY(-80, 0), LAND(5, 0), LAND_TURNING(5, 36), BASE(10, 0);

		final float pitch;
		final float turn;

		Scene(float pitch, float turn) {
			this.pitch = pitch;
			this.turn = turn;
		}
	}

	private static int startX;
	private static int startZ;
	private static final JsonObject RESULT = new JsonObject();
	private static final JsonArray SCENES = new JsonArray();
	// Only used between two frames, on the game's own thread.
	private static Scene looking;
	private static long lookingSince;
	private static FrameTimes frames;
	private static long lastFrame;
	private static int activeFrames;
	private static long cpuTime;
	private static long collections;
	private static long startMillis;

	private RealPlay() {}

	static void frameDone(Minecraft minecraft, long now) {
		if (frames != null) {
			frames.add(now - lastFrame);
			if (minecraft.isWindowActive()) activeFrames++;
		}
		lastFrame = now;
		if (looking == null || minecraft.player == null) return;
		// Also while standing still, in case somebody bumps the mouse.
		float yaw = (float) ((now - lookingSince) / 1e9 * looking.turn % 360);
		minecraft.player.setYRot(yaw);
		minecraft.player.setXRot(looking.pitch);
		minecraft.player.yRotO = yaw;
		minecraft.player.xRotO = looking.pitch;
	}

	static void play() {
		try {
			if (MODE.equals("prepare")) prepare();
			else measure();
			RESULT.addProperty("finished", true);
		} catch (Throwable t) {
			LOGGER.error("Real play stopped", t);
			RESULT.addProperty("error", t.toString());
		}
		try {
			LongPlay.game(minecraft -> {
				save(minecraft);
				minecraft.stop();
				return null;
			});
		} catch (Exception e) {
			LOGGER.error("Could not finish", e);
		}
	}

	private static void prepare() throws Exception {
		LongPlay.waitFor("the first screen", 180, m -> Game.screen(m) != null && !Game.hasOverlay(m));
		LongPlay.pause(3);
		LongPlay.game(m -> {
			m.options.save();
			return null;
		});
	}

	private static void measure() throws Exception {
		LongPlay.waitFor("the title screen", 180, LongPlay::atTitle);
		LongPlay.pause(3);
		LongPlay.create("Real play", System.getProperty("benchmark.seed", "1"));
		LongPlay.waitPlaying();
		LongPlay.commands("gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule random_tick_speed 0",
				"gamerule send_command_feedback false", "difficulty peaceful", "time set noon", "weather clear", "gamemode survival @a");
		// The world's own starting point is on dry land, and the same for the same seed.
		BlockPos start = LongPlay.game(m -> m.getSingleplayerServer().getRespawnData().pos());
		startX = start.getX();
		startZ = start.getZ();
		toStart();
		LongPlay.pause(2);
		LongPlay.waitFor("the view", 170, m -> Script.chunksLoaded(m) == Script.chunksExpected(m));
		LongPlay.waitFor("the picture of the view", 170, m -> m.levelRenderer.hasRenderedAllSections());
		LongPlay.commands("kill @e[type=!player]");
		// Without this, trees could hide the sky.
		LongPlay.commands(at(0, 0) + "fill ~-12 ~ ~-12 ~12 ~40 ~12 air");
		LongPlay.commands(animals().toArray(String[]::new));
		LongPlay.commands(base().toArray(String[]::new));
		LongPlay.commands(hotbar().toArray(String[]::new));
		// Every scene once before anything counts, so that Java has seen all of it.
		for (Scene scene : Scene.values()) {
			goTo(scene);
			LongPlay.pause(WARM_UP / Scene.values().length);
		}
		for (int i = 0; i < SIZES.length; i++) {
			String[] size = SIZES[i].split("x");
			LongPlay.resize(Integer.parseInt(size[0]), Integer.parseInt(size[1]));
			for (Scene scene : Scene.values()) scene(scene, SIZES[i], i == 0);
		}
		RESULT.addProperty("entities", LongPlay.game(BusyScene::entities));
	}

	private static void scene(Scene scene, String size, boolean picture) throws Exception {
		goTo(scene);
		LongPlay.pause(5);
		LongPlay.waitFor("the picture of the view", 170, m -> m.levelRenderer.hasRenderedAllSections());
		LongPlay.game(m -> {
			if (Game.screen(m) != null) throw new IllegalStateException("A screen is open: " + Game.screen(m));
			if (m.player.isUnderWater()) throw new IllegalStateException("The player is under water");
			frames = new FrameTimes();
			activeFrames = 0;
			collections = Script.collectionMillis();
			startMillis = System.currentTimeMillis();
			cpuTime = THREADS.getCurrentThreadCpuTime();
			return null;
		});
		LongPlay.pause(SECONDS);
		LongPlay.game(m -> {
			long cpu = THREADS.getCurrentThreadCpuTime() - cpuTime;
			JsonObject result = frames.summary();
			int count = result.get("frames").getAsInt();
			frames = null;
			result.addProperty("scene", scene.name());
			result.addProperty("size", size);
			result.addProperty("realWidth", m.getWindow().getWidth());
			result.addProperty("realHeight", m.getWindow().getHeight());
			result.addProperty("mainThreadMsPerFrame", cpu / 1e6 / count);
			result.addProperty("windowActivePercent", 100.0 * activeFrames / count);
			result.addProperty("garbageCollectorMs", Script.collectionMillis() - collections);
			result.addProperty("startMillis", startMillis);
			result.addProperty("endMillis", System.currentTimeMillis());
			SCENES.add(result);
			LOGGER.info("{} at {}: {}", scene, size, result);
			if (picture && scene.turn == 0) Game.screenshot(m);
			return null;
		});
		// Pictures are named after the second they were taken in.
		LongPlay.pause(1.1);
	}

	private static void goTo(Scene scene) throws Exception {
		if (scene == Scene.BASE) LongPlay.commands(AT_BASE + "tp @a ~0.5 ~ ~-7");
		else toStart();
		LongPlay.game(m -> {
			looking = scene;
			lookingSince = System.nanoTime();
			return null;
		});
	}

	private static void toStart() throws Exception {
		LongPlay.commands(at(0, 0) + "tp @a ~0.5 ~ ~0.5");
	}

	/** Runs a command on the ground, this many blocks away from the starting point. */
	private static String at(long x, long z) {
		return "execute positioned " + (startX + x) + " 0 " + (startZ + z) + " positioned over motion_blocking_no_leaves run ";
	}

	private static List<String> hotbar() {
		List<String> commands = new ArrayList<>();
		String[] items = {"diamond_sword[enchantment_glint_override=true]", "diamond_pickaxe", "bow", "cooked_beef 32", "oak_planks 64", "torch 48", "water_bucket",
				"ender_pearl 16", "golden_apple 5"};
		for (int i = 0; i < items.length; i++) commands.add("item replace entity @a hotbar." + i + " with " + items[i]);
		String[] armor = {"armor.head with diamond_helmet", "armor.chest with diamond_chestplate", "armor.legs with diamond_leggings", "armor.feet with diamond_boots", "weapon.offhand with shield"};
		for (String piece : armor) commands.add("item replace entity @a " + piece);
		return commands;
	}

	private static List<String> animals() {
		List<String> commands = new ArrayList<>();
		String[] kinds = {"cow", "sheep", "chicken", "pig"};
		for (int i = 0; i < 16; i++) {
			// In a ring, so some are in view in every direction. Without a will of their own, so every pack sees the same ones.
			long x = Math.round(Math.cos(i * Math.PI / 8) * (8 + i % 3 * 5)), z = Math.round(Math.sin(i * Math.PI / 8) * (8 + i % 3 * 5));
			commands.add(at(x, z) + "summon " + kinds[i % 4] + " ~0.5 ~ ~0.5 {PersistenceRequired:1b,NoAI:1b,Rotation:[" + i * 50 + "f,0f]}");
		}
		return commands;
	}

	/** An open house with what players put in one: chests, furnaces that burn, signs, frames, beds, lamps, plants, villagers. */
	private static List<String> base() {
		List<String> commands = new ArrayList<>();
		commands.add(at(0, BASE_Z) + "summon marker ~ ~ ~ {Tags:[\"base\"]}");
		List<String> blocks = new ArrayList<>(List.of("fill ~-12 ~ ~-10 ~12 ~9 ~14 air", "fill ~-12 ~-1 ~-10 ~12 ~-1 ~14 grass_block",
				"fill ~-10 ~ ~ ~10 ~ ~12 oak_planks", "fill ~-10 ~1 ~12 ~10 ~6 ~12 stone_bricks", "fill ~-10 ~1 ~ ~-10 ~6 ~12 oak_log", "fill ~10 ~1 ~ ~10 ~6 ~12 oak_log",
				"fill ~-10 ~7 ~ ~10 ~7 ~12 dark_oak_planks", "fill ~-6 ~3 ~12 ~6 ~5 ~12 glass"));
		String[] shelf = {"chest[facing=north]", "furnace[facing=north,lit=true]", "chest[facing=north]", "barrel", "chest[facing=north]", "bookshelf", "crafting_table"};
		for (int x = -9; x <= 9; x++) {
			blocks.add("setblock ~" + x + " ~1 ~11 " + shelf[(x + 9) % 7]);
			if (x % 2 == 0) blocks.add("setblock ~" + x + " ~2 ~11 " + (x % 4 == 0 ? "chest[facing=north]" : "decorated_pot"));
			if (x % 3 == 0) blocks.add("setblock ~" + x + " ~6 ~6 lantern[hanging=true]");
			if (x % 4 == 0) blocks.add("setblock ~" + x + " ~1 ~8 enchanting_table");
		}
		for (int z = 1; z <= 9; z += 2) {
			blocks.add("setblock ~-9 ~3 ~" + z + " oak_wall_sign[facing=east]{front_text:{messages:[\"Chest\",\"" + z + "\",\"Stone\",\"\"]}}");
			blocks.add("setblock ~9 ~3 ~" + z + " wall_torch[facing=west]");
			blocks.add("setblock ~-9 ~1 ~" + z + " potted_poppy");
			blocks.add("summon item_frame ~9 ~2 ~" + z + " {Facing:4b,Item:{id:\"" + (z % 4 == 1 ? "diamond_sword" : "map") + "\",count:1}}");
		}
		for (int i = 0; i < 6; i++) blocks.add("summon villager ~" + (i * 2 - 5) + " ~1 ~" + (4 + i % 2 * 2) + " {NoAI:1b,Rotation:[180f,0f]}");
		for (int i = 0; i < 4; i++) {
			blocks.add("summon armor_stand ~" + (i * 4 - 6) + " ~1 ~9.5 {Rotation:[180f,0f],equipment:{head:{id:\"iron_helmet\",count:1},chest:{id:\"diamond_chestplate\",count:1},legs:{id:\"iron_leggings\",count:1},feet:{id:\"iron_boots\",count:1}}}");
		}
		for (int i = 0; i < 6; i++) blocks.add("summon sheep ~" + (i * 3 - 8) + " ~ ~-2 {NoAI:1b,PersistenceRequired:1b,Rotation:[" + i * 60 + "f,0f]}");
		for (String block : blocks) commands.add(AT_BASE + block);
		return commands;
	}

	private static void save(Minecraft minecraft) throws IOException {
		RESULT.add("scenes", SCENES);
		RESULT.addProperty("graphics", Game.graphics());
		RESULT.addProperty("java", System.getProperty("java.vm.version"));
		RESULT.addProperty("maxHeapMb", Runtime.getRuntime().maxMemory() / 1048576);
		RESULT.addProperty("renderDistance", minecraft.options.renderDistance().get());
		JsonArray mods = new JsonArray();
		FabricLoader.getInstance().getAllMods().stream().filter(mod -> mod.getContainingMod().isEmpty())
				.map(mod -> mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString()).sorted().forEach(mods::add);
		RESULT.add("mods", mods);
		Files.writeString(OUT, new GsonBuilder().setPrettyPrinting().create().toJson(RESULT));
	}
}
