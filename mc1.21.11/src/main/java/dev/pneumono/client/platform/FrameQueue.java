package dev.pneumono.client.platform;

import dev.pneumono.client.Modules;
import dev.pneumono.core.Setting;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.opengl.GL32C;

/**
 * When the graphics card is the slow part, the driver lets several frames pile up, and each one adds a frame of delay. This
 * waits until only a few are left. Minecraft 26.4.1 does this by itself, with one.
 */
public final class FrameQueue {
	public static final Setting.Num SETTING = new Setting.Num("queue", "Frames waiting for graphics card", 1, 1, 3, 1);
	private static final long TIMEOUT = 1_000_000_000L;
	private static final LongArrayFIFOQueue SENT = new LongArrayFIFOQueue();
	/** VulkanMod replaces OpenGL, and has its own setting for this. */
	public static final boolean AVAILABLE = !FabricLoader.getInstance().isModLoaded("vulkanmod");

	/** Whether the queue is shorter without changing the setting. */
	public static final boolean BY_DEFAULT = AVAILABLE;

	private FrameQueue() {}

	public static void beforeFrame() {
		int allowed = Modules.LOW_LATENCY.on() ? SETTING.asInt() : 0;
		while (SENT.size() > allowed) {
			long fence = SENT.dequeueLong();
			if (allowed > 0) GL32C.glClientWaitSync(fence, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, TIMEOUT);
			GL32C.glDeleteSync(fence);
		}
	}

	public static void afterFrame() {
		if (!AVAILABLE || !Modules.LOW_LATENCY.on()) return;
		long fence = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
		if (fence != 0) SENT.enqueue(fence);
	}
}
