package dev.pneumono.client.vulkan;

import com.mojang.blaze3d.buffers.GpuBuffer;
import dev.pneumono.client.WideView;
import dev.pneumono.core.Turns;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.memory.MemoryTypes;
import net.vulkanmod.vulkan.memory.buffer.Buffer;
import net.vulkanmod.vulkan.memory.buffer.UniformBuffer;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * In every frame the game gives the graphics card a few new numbers: how wide it looks and how far, where the camera is, the time, the size
 * of the window. These are about 120 bytes, but VulkanMod keeps them in the card's own memory. So before every frame it handed the card a
 * job of its own, only to copy them there, and the frame had to wait for that. In a small window on a Windows PC, 9% of the main thread's
 * time went into handing over that job. Here the card reads them right where the processor wrote them, as it already does with the corners
 * of mobs and items. One for each buffer of the game with such numbers, render thread only.
 */
public final class FrameNumbers {
	/** Bigger things are better off in the card's own memory. */
	private static final int MOST = 256;
	/** How many frames the card got so far. */
	public static int frames;
	/** For the tests: to have VulkanMod copy them all, with everything else as it is. */
	public static boolean copyAll;

	/** Where VulkanMod keeps them. */
	public final Buffer own;
	private final List<Buffer> places = new ArrayList<>();
	private final Turns turns = new Turns();
	/** Where the last numbers are. */
	private Buffer place;
	private int last = -2;

	public FrameNumbers(Buffer own) {
		this.own = place = own;
	}

	/** Whether this can be a buffer with such numbers. */
	public static boolean fit(GpuBuffer buffer) {
		return buffer.usage() == (GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST) && buffer.size() <= MOST;
	}

	/** @return where the card finds them from now on. If that is VulkanMod's {@link #own} memory, they still have to be copied there */
	public Buffer write(long start, ByteBuffer numbers) {
		int bytes = numbers.remaining();
		Buffer before = place;
		if (bytes == own.getBufferSize()) {
			place = often() ? next() : own;
		} else if (place != own) {
			// Only some of them are new. The game never does that with these, but another mod could.
			place = next();
			if (place != before) MemoryUtil.memCopy(before.getDataPtr(), place.getDataPtr(), own.getBufferSize());
		}
		if (place != own) MemoryUtil.memCopy(MemoryUtil.memAddress(numbers), place.getDataPtr() + start, bytes);
		return place;
	}

	/** Most buffers are written once and then read in thousands of frames. So nothing changes for them until they are new in two frames in a row. */
	private boolean often() {
		boolean often = !places.isEmpty() || frames - last == 1;
		last = frames;
		return often && !copyAll && WideView.on();
	}

	private Buffer next() {
		int turn = turns.next(frames, Renderer.getFramesNum());
		if (turn == places.size()) places.add(new UniformBuffer((int) own.getBufferSize(), MemoryTypes.HOST_MEM));
		return places.get(turn);
	}

	/** Gives the memory back, once no frame uses it any more. VulkanMod does that with its own. */
	public void free() {
		for (Buffer place : places) place.scheduleFree();
		places.clear();
		place = own;
	}

	/** A buffer of the game. */
	public interface Holder {
		/** @return false if VulkanMod has to copy them */
		boolean pneumono$write(long start, ByteBuffer numbers);
	}
}
