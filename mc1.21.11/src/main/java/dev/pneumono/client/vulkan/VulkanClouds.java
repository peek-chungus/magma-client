package dev.pneumono.client.vulkan;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import dev.pneumono.client.PneumonoClient;
import net.minecraft.util.Util;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * VulkanMod makes all clouds again whenever the player or the wind has moved by one cloud, which is 12 blocks. That stops the
 * picture for a few milliseconds, every few seconds while walking. This makes them on another thread, and with a few extra around
 * the edge, so that they stay right for a while after the player has moved on.
 */
public final class VulkanClouds {
	/** Counted in clouds. The ones on screen are good for a camera up to this far from where they were made for. */
	public static final int MARGIN = 8;
	/** Nobody walks or flies this far in the time it takes to make new ones. */
	public static final int WARP = 4 * MARGIN;

	/** Only one thread uses this at a time: first the one that makes the clouds, then the render thread, until it has sent them off. */
	private final Tesselator memory = new Tesselator();
	private CompletableFuture<MeshData> work;
	private boolean wanted;
	private int x;
	private int z;
	private static int used;

	public static int distance(int x, int z, int otherX, int otherZ) {
		return Math.max(Math.abs(x - otherX), Math.abs(z - otherZ));
	}

	/** Does nothing while the last ones are still being made. */
	public void start(int x, int z, Function<Tesselator, MeshData> maker) {
		if (work != null) return;
		this.x = x;
		this.z = z;
		wanted = true;
		// The other threads of the game may all be busy with a new world for a while
		work = CompletableFuture.supplyAsync(() -> maker.apply(memory), Util.ioPool());
	}

	/** Whether new clouds are done that are good for a camera here. */
	public boolean readyFor(int cameraX, int cameraZ) {
		if (work == null || !work.isDone()) return false;
		if (wanted && !work.isCompletedExceptionally() && distance(x, z, cameraX, cameraZ) <= MARGIN) return true;
		if (work.isCompletedExceptionally()) PneumonoClient.LOGGER.warn("Could not make clouds in the background", work.exceptionNow());
		else if (work.join() != null) work.join().close();
		work = null;
		return false;
	}

	public int x() {
		return x;
	}

	public int z() {
		return z;
	}

	/** Hands them over, or null if there are no clouds in sight. */
	public MeshData take() {
		MeshData clouds = work.join();
		work = null;
		used++;
		return clouds;
	}

	/** For tests: how often clouds from the background came on screen. */
	public static int used() {
		return used;
	}

	/** Something else has changed, so the ones that are being made are no use. */
	public void drop() {
		wanted = false;
	}
}
