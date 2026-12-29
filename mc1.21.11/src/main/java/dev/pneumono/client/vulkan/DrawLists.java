package dev.pneumono.client.vulkan;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.vulkanmod.render.chunk.buffer.DrawParametersBuffer;
import net.vulkanmod.render.vertex.TerrainRenderType;
import org.lwjgl.system.MemoryUtil;

import java.util.function.LongSupplier;

/**
 * VulkanMod has a list of what to draw for each 128 blocks of the world in view: 17 MB in all, or 83 MB at view distance 32. With
 * each new world it gave them back, asked for new ones and filled those number by number. Here the next world gets the lists of the
 * last one, and an empty one is copied into them. Only used on the render thread, like VulkanMod's own.
 */
public final class DrawLists {
	private static final LongArrayList UNUSED = new LongArrayList();
	private static long empty;
	/** How many the new world has so far. */
	private static int taken;

	private DrawLists() {}

	/** @param make makes one the way VulkanMod does */
	public static long take(LongSupplier make) {
		if (empty == 0) empty = make.getAsLong();
		// Where the lists for one more kind of block would start
		long size = DrawParametersBuffer.getParamsPtr(0, 0, TerrainRenderType.VALUES.length, 0);
		long list = UNUSED.isEmpty() ? MemoryUtil.nmemAlignedAlloc(32, size) : UNUSED.popLong();
		MemoryUtil.memCopy(empty, list, size);
		taken++;
		return list;
	}

	/** Its world is gone. */
	public static void keep(long list) {
		UNUSED.add(list);
	}

	/** The new world has all it needs. The Nether needs fewer than the overworld, so some stay for the way back, but not more than are in use. */
	public static void worldIsReady() {
		while (UNUSED.size() > taken) MemoryUtil.nmemAlignedFree(UNUSED.popLong());
		taken = 0;
	}
}
