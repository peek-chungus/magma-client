package dev.pneumono.client.platform;

import dev.pneumono.client.Modules;
import dev.pneumono.core.Setting;

/**
 * Finished frames waiting to be shown make everything feel late. Minecraft 26.4.1 already lets only one frame wait for the
 * graphics card, but on Windows it lets two wait for the screen.
 */
public final class FrameQueue {
	public static final Setting.Bool SETTING = new Setting.Bool("short_queue", "One frame at a time (needs restart)", false);

	/** Mac and Linux show frames another way, where this does nothing. */
	public static final boolean AVAILABLE = System.getProperty("os.name").startsWith("Windows");

	/** Whether the queue is shorter without changing the setting. */
	public static final boolean BY_DEFAULT = false;

	private FrameQueue() {}

	public static int windowsFrames(int normal) {
		return Modules.LOW_LATENCY.on() && SETTING.get() ? 1 : normal;
	}
}
