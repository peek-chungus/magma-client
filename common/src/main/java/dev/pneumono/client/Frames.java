package dev.pneumono.client;

import dev.pneumono.core.FrameStats;

/** Times every rendered frame. */
public final class Frames {
	public static final FrameStats RECENT = new FrameStats(1000);
	private static long last;

	private Frames() {}

	public static void onFrame() {
		long now = System.nanoTime();
		if (last != 0) {
			RECENT.record(now - last);
			Benchmark.onFrame(now, now - last);
		}
		last = now;
	}
}
