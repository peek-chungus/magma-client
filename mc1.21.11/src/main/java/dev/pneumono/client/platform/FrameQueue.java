package dev.pneumono.client.platform;

import dev.pneumono.client.InputDelay;
import dev.pneumono.client.Modules;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.opengl.GL32C;

/**
 * When the graphics card is the slow part, the driver lets several frames pile up, and each one adds a frame of delay. This
 * waits until only one is left. Minecraft 26.4.1 does this by itself.
 */
public final class FrameQueue {
	private static final long TIMEOUT = 1_000_000_000L;
	private static final LongArrayFIFOQueue SENT = new LongArrayFIFOQueue();
	/** VulkanMod replaces OpenGL, and has its own setting for this. */
	private static final boolean OPENGL = !FabricLoader.getInstance().isModLoaded("vulkanmod");

	private FrameQueue() {}

	public static void beforeFrame() {
		int allowed = Modules.LOW_LATENCY.on() ? 1 : 0;
		if (SENT.size() <= allowed) return;
		long start = System.nanoTime();
		while (SENT.size() > allowed) {
			long fence = SENT.dequeueLong();
			if (allowed > 0) GL32C.glClientWaitSync(fence, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, TIMEOUT);
			GL32C.glDeleteSync(fence);
		}
		InputDelay.waitedInLine(start);
	}

	public static void afterFrame() {
		if (!OPENGL || !Modules.LOW_LATENCY.on()) return;
		long fence = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
		if (fence != 0) SENT.enqueue(fence);
	}
}
