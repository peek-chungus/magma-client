package dev.pneumono.client.platform;

import dev.pneumono.client.InputDelay;
import dev.pneumono.core.FramePacer;

/** The game's own limiter loses time with every late frame. Those that wait for the screen often are a little late, so this makes up for it. */
public final class FrameLimiter {
	private static final FramePacer PACER = new FramePacer();

	private FrameLimiter() {}

	public static void limit(int fps) {
		InputDelay.sleepUntil(PACER.begin(System.nanoTime(), fps));
		PACER.end();
	}
}
