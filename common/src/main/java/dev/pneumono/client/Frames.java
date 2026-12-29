package dev.pneumono.client;

import dev.pneumono.core.RecentLow;
import net.minecraft.client.Minecraft;

/** Times every rendered frame. */
public final class Frames {
	public static final RecentLow LOW = new RecentLow();
	private static long last;

	private Frames() {}

	public static void onFrame() {
		long now = System.nanoTime();
		if (last != 0) {
			// The long frames while a world opens say nothing about playing in it.
			if (Minecraft.getInstance().level == null) LOW.clear();
			else LOW.record(now, now - last);
			Benchmark.onFrame(now, now - last);
		}
		last = now;
	}
}
