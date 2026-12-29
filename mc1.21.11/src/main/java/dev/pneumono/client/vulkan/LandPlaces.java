package dev.pneumono.client.vulkan;

import net.vulkanmod.vulkan.memory.MemoryTypes;
import net.vulkanmod.vulkan.memory.buffer.UniformBuffer;

/**
 * Where the parts of the world are and how far they are faded in, for one piece of land. VulkanMod has a buffer of its own for each piece,
 * so it had to describe a new buffer to the graphics card for every piece it draws, twice per frame. Here all pieces share a big one,
 * and the card only hears how far in to look. Render thread only.
 */
public final class LandPlaces extends UniformBuffer {
	/** More than there are pieces at a view distance of 32 chunks. With more than that there is a second buffer. */
	private static final int PIECES = 400;
	private static Shared last;

	private Shared shared;

	public LandPlaces(int size) {
		super(size, MemoryTypes.HOST_MEM);
	}

	/** Called by VulkanMod's constructor, before anything here is set. */
	@Override
	public void createBuffer(long size) {
		if (last == null || last.taken + size > last.getBufferSize()) last = new Shared((int) size * PIECES);
		shared = last;
		id = shared.getId();
		allocation = shared.getAllocation();
		dataPtr = shared.getDataPtr() + shared.taken;
		offset = shared.taken;
		bufferSize = size;
		shared.taken += (int) size;
		shared.users++;
	}

	/** The world is gone. The memory goes back with the last piece, once no frame uses it any more. */
	@Override
	public void scheduleFree() {
		if (shared == null || --shared.users > 0) return;
		shared.scheduleFree();
		if (last == shared) last = null;
		shared = null;
	}

	private static final class Shared extends UniformBuffer {
		private int taken, users;

		private Shared(int size) {
			super(size, MemoryTypes.HOST_MEM);
		}
	}
}
