package dev.pneumono.client.platform;

import dev.pneumono.core.FramePacer;
import org.lwjgl.glfw.GLFW;

/** Sleeps for most of the wait between frames, then watches the clock for the last bit, where sleeping is too imprecise. */
public final class FrameLimiter {
	private static final FramePacer PACER = new FramePacer();

	private FrameLimiter() {}

	public static void limit(int fps) {
		long target = PACER.begin(System.nanoTime(), fps);
		for (long now; (now = System.nanoTime()) < target; ) {
			long sleep = PACER.sleepTime(now);
			if (sleep > 0) {
				// Input ends this early, which keeps the game reading it as it arrives, like the normal limiter does.
				GLFW.glfwWaitEventsTimeout(sleep / 1e9);
				PACER.slept(sleep, System.nanoTime() - now);
			} else {
				Thread.onSpinWait();
			}
		}
		PACER.end();
		GLFW.glfwPollEvents();
	}
}
