package dev.pneumono.client;

import dev.pneumono.client.platform.Game;
import dev.pneumono.core.RecentLow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;

/** Times every rendered frame. */
public final class Frames {
	public static final RecentLow LOW = new RecentLow();
	private static long last;
	private static long length;
	private static boolean playing;

	private Frames() {}

	public static void onFrame() {
		long now = System.nanoTime();
		if (last != 0) length = now - last;
		boolean before = playing;
		playing = playing();
		if (!playing) LOW.clear();
		else if (before) LOW.record(now, length);
		if (last != 0) Benchmark.onFrame(now, length);
		last = now;
	}

	/** The long frames of a loading screen, or of a window in the background with its lower FPS limit, say nothing about playing. */
	private static boolean playing() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level != null && minecraft.isWindowActive() && !Game.loading() && !(Game.screen() instanceof LevelLoadingScreen);
	}

	/** How long the last frame took, with all waiting. */
	public static long length() {
		return length;
	}
}
