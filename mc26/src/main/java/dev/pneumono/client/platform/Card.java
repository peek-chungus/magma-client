package dev.pneumono.client.platform;

import dev.pneumono.client.InputDelay;
import dev.pneumono.core.Watcher;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkSemaphoreWaitInfo;

import java.nio.LongBuffer;

/** Knows when the graphics card finished a picture. The game has one semaphore for that, from start to end. */
public final class Card {
	private static final long TIMEOUT = 100_000_000;
	private static final LongBuffer COUNT = MemoryUtil.memAllocLong(1), SEMAPHORE = MemoryUtil.memAllocLong(1), WORK = MemoryUtil.memAllocLong(1);
	private static final VkSemaphoreWaitInfo WAIT = VkSemaphoreWaitInfo.calloc().sType$Default().semaphoreCount(1).pSemaphores(SEMAPHORE).pValues(WORK);
	private static final Watcher DONE = new Watcher("pneumono watches the card", (picture, work) -> finished(work), InputDelay::done);

	private static InputDelay.Screen screen;
	private static volatile VkDevice device;
	/** The last thing that it got to do, or 0 if it is known to be done. */
	private static long lastWork;
	private static long lastPicture;

	private Card() {}

	/** The window has a new line of pictures, which can tell when each one gets on the screen. */
	static void watchFor(InputDelay.Screen made) {
		screen = made;
		InputDelay.screen(made);
	}

	/** The game is about to throw that line away. */
	static void stop() {
		screen = null;
		InputDelay.screen(null);
		DONE.clear();
		lastWork = 0;
	}

	/** It got work, and counts up to this number when that is done. */
	public static void sent(VkDevice device, long semaphore, long work) {
		if (screen == null || !InputDelay.asks(screen)) return;
		SEMAPHORE.put(0, semaphore);
		Card.device = device;
		lastWork = work;
		lastPicture = InputDelay.picture();
		DONE.watch(lastPicture, work);
	}

	/** Only for the thread that watches. */
	private static boolean finished(long work) {
		WORK.put(0, work);
		return VK12.vkWaitSemaphores(device, WAIT, TIMEOUT) == VK12.VK_SUCCESS;
	}

	/** A thread that waits for something may wake up late. The game's own is awake now, so it looks too. */
	static void look() {
		if (lastWork == 0 || VK12.vkGetSemaphoreCounterValue(device, SEMAPHORE.get(0), COUNT) != VK12.VK_SUCCESS || COUNT.get(0) < lastWork) return;
		lastWork = 0;
		InputDelay.done(lastPicture, System.nanoTime());
	}
}
