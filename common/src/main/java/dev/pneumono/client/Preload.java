package dev.pneumono.client;

import dev.pneumono.client.platform.Pc;
import dev.pneumono.client.start.ClassList;
import dev.pneumono.client.start.EarlyStart;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;

/**
 * Java loads each class when the game first needs it. Opening the inventory for the first time needs about a hundred, and the
 * picture stands still until they are in. This loads them in the background while the player is still on the title screen.
 * Loading only reads the code. None of it runs until the game calls it, so the game behaves the same.
 *
 * <p>"Quick start" does this for the title screen, but leaves out the classes that mods change. Here they are on the list too. The
 * parts of Mixin that change them are not: if it needed one that this thread is loading, both would wait for each other forever.
 */
public final class Preload {
	public static final String LIST = "play-ahead.txt";
	private static boolean started;
	private static volatile int loaded = -1;

	private Preload() {}

	static void start() {
		if (started) return;
		started = true;
		EarlyStart.loadWhatChangedCodeUses();
		BackgroundJobs.start("preload", Preload::run);
	}

	/** How many classes were loaded, or -1 while that is still going on. */
	public static int loaded() {
		return loaded;
	}

	private static void run() {
		long start = System.nanoTime();
		int count = 0;
		try {
			for (String name : ClassList.read(LIST)) {
				long job = System.nanoTime();
				if (load(ClassList.name(name))) count++;
				BackgroundJobs.rest(job);
			}
		} catch (IOException e) {
			PneumonoClient.LOGGER.warn("Could not load classes ahead of time", e);
		}
		loaded = count;
		PneumonoClient.LOGGER.info("Loaded {} classes ahead of time in {} ms", count, (System.nanoTime() - start) / 1_000_000);
		// The F3 screen asks the system for this the first time it opens. The game remembers the answer.
		Pc.cpuName();
		if (FabricLoader.getInstance().isModLoaded("vulkanmod")) prepareLetters();
	}

	/**
	 * VulkanMod sends letters that are not in the game's own font, which servers like to use, through what used to be OpenGL. That
	 * part starts up when the first such letter comes on screen, and looks for the computer's OpenGL.
	 */
	private static void prepareLetters() {
		try {
			Class.forName("org.lwjgl.opengl.GL11");
		} catch (ClassNotFoundException | LinkageError e) {
			PneumonoClient.LOGGER.debug("No OpenGL", e);
		}
	}

	/** Mods come and go, so a class that is not there is fine. One that can't be loaded fails again when the game asks for it. */
	private static boolean load(String name) {
		try {
			Class<?> type = Class.forName(name, false, Preload.class.getClassLoader());
			// Java checks the code of a class the first time it is used, which takes as long as loading it. Listing the constructors does that now.
			type.getDeclaredConstructors();
			return true;
		} catch (ClassNotFoundException | LinkageError | RuntimeException e) {
			return false;
		}
	}
}
