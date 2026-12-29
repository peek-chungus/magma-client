package dev.pneumono.client.platform;

import com.mojang.renderpearl.util.dx.Win32Handle;
import com.mojang.renderpearl.util.dx.dxgi.DXGISwapchain3;
import dev.pneumono.client.InputDelay;
import dev.pneumono.client.Modules;
import dev.pneumono.core.Watcher;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkSemaphoreWaitInfo;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.LongBuffer;

/**
 * The line of finished pictures on Windows, where the game shows them through Direct3D. With VSync the game wants at most 2 of them to
 * wait there. But Windows only accepts that from a game that waits for a free place itself, and Minecraft 26.4.1 doesn't, so 3 of them
 * can wait. This does the waiting, before the game reads the mouse. Windows also knows when a picture got on the screen.
 */
public final class WindowsScreen implements InputDelay.Screen {
	/** Tells Windows that the game will do the waiting. */
	private static final int WAITABLE = 64;
	/** In milliseconds, so that nothing can hold up the game for long. */
	private static final int PATIENCE = 100;
	private static final int GET_FRAME_STATISTICS = 16, GET_LAST_PRESENT_COUNT = 17;

	private static final Watcher DONE = new Watcher("pneumono watches the card", (picture, work) -> Card.finished(work), InputDelay::done);

	private static boolean vsync;
	/** Whether the line that the game has now was made for this. */
	private static boolean ours;
	private static WindowsScreen current;

	private final MemorySegment line;
	private final MemorySegment statistics;
	private final MemorySegment presentCount;
	private final Win32Handle place;
	/** Places in the line that were taken, or will be by the next picture, and that nobody has waited for yet. */
	private int owed = 1;
	private boolean stuck;
	/** How far Windows' numbers of pictures are ahead of ours. */
	private int ahead;
	private int lastShown;
	private int lastRefresh;
	private long lastTime;
	private double step;

	private WindowsScreen(DXGISwapchain3 made) {
		line = made.address();
		MemorySegment functions = line.reinterpret(8).get(ValueLayout.ADDRESS, 0).reinterpret((GET_LAST_PRESENT_COUNT + 1) * 8L);
		statistics = functions.getAtIndex(ValueLayout.ADDRESS, GET_FRAME_STATISTICS);
		presentCount = functions.getAtIndex(ValueLayout.ADDRESS, GET_LAST_PRESENT_COUNT);
		place = made.waitHandle();
	}

	/** Whether the game needs a new line of pictures, because this was turned on or off. Without VSync no picture has to wait. */
	public static boolean outdated() {
		return ours != (vsync && Modules.LOW_LATENCY.on());
	}

	public static void vsync(boolean on) {
		vsync = on;
	}

	/** The game makes a new line of pictures. */
	public static int flags(int flags) {
		ours = vsync && Modules.LOW_LATENCY.on();
		return ours ? flags | WAITABLE : flags;
	}

	public static void made(DXGISwapchain3 made) {
		if (!ours || current != null) return;
		current = new WindowsScreen(made);
		InputDelay.screen(current);
	}

	/** The game is about to throw its line of pictures away. */
	public static void gone() {
		if (current == null) return;
		InputDelay.screen(null);
		DONE.clear();
		Card.lastWork = 0;
		current.place.close();
		current = null;
	}

	/** The graphics card got the work for a picture, and counts up to this number when it is done. */
	public static void submitted(VkDevice device, long semaphore, long work) {
		if (current != null && InputDelay.asks(current)) Card.watch(device, semaphore, work);
	}

	/** The game is about to hand over a picture. Those of loading screens come in the middle of a frame, so nobody has waited for a place yet. */
	public static void beforeShow() {
		if (current != null) current.waitForPlace();
	}

	public static void handedOver() {
		if (current == null) return;
		current.owed++;
		if (Direct3D.ask(current.presentCount, current.line)) current.ahead = Direct3D.ANSWER.get(ValueLayout.JAVA_INT, 0) - (int) InputDelay.picture();
	}

	@Override
	public void waitForPlace() {
		if (owed == 0) return;
		long start = System.nanoTime();
		while (owed > 0 && place.waitSingleObject(stuck ? 0 : PATIENCE, false) == 0) owed--;
		stuck = owed > 0;
		InputDelay.waited(start);
	}

	@Override
	public void look() {
		Card.look();
		if (!Direct3D.ask(statistics, line)) return;
		int shown = Direct3D.ANSWER.get(ValueLayout.JAVA_INT, 0), shownAt = Direct3D.ANSWER.get(ValueLayout.JAVA_INT, 4), refresh = Direct3D.ANSWER.get(ValueLayout.JAVA_INT, 8);
		long time = Direct3D.ANSWER.get(ValueLayout.JAVA_LONG, 16);
		if (time == 0) return;
		if (refresh != lastRefresh) {
			if (lastTime != 0) step = (double) (time - lastTime) / (refresh - lastRefresh);
			lastRefresh = refresh;
			lastTime = time;
		}
		if (shown == lastShown) return;
		// This is when the last refresh was, and the picture may have come up in one before it
		if (refresh != shownAt && step == 0) return;
		lastShown = shown;
		InputDelay.shown(shown - ahead, Clock.time(time - (long) (step * (refresh - shownAt))));
	}

	/** For the functions of Direct3D that the game doesn't use. */
	private static final class Direct3D {
		static final MemorySegment ANSWER = Arena.global().allocate(32, 8);
		private static final MethodHandle ASK = Linker.nativeLinker().downcallHandle(FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));

		static boolean ask(MemorySegment function, MemorySegment of) {
			try {
				return (int) ASK.invokeExact(function, of, ANSWER) == 0;
			} catch (Throwable e) {
				throw new IllegalStateException(e);
			}
		}
	}

	/** Windows' clock, in Java's times. Java uses the same clock, but may count from another moment. */
	private static final class Clock {
		private static final double TICK;
		private static final long START;

		static {
			FunctionDescriptor ask = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS);
			MethodHandle perSecond = Win32Handle.loadKernelFunc("QueryPerformanceFrequency", ask), now = Win32Handle.loadKernelFunc("QueryPerformanceCounter", ask);
			try (Arena arena = Arena.ofConfined()) {
				MemorySegment answer = arena.allocate(ValueLayout.JAVA_LONG);
				int ignored = (int) perSecond.invokeExact(answer);
				TICK = 1e9 / answer.get(ValueLayout.JAVA_LONG, 0);
				long start = Long.MAX_VALUE;
				for (int i = 0; i < 10; i++) {
					ignored = (int) now.invokeExact(answer);
					// Something can come in between, so the smallest one is right
					start = Math.min(start, System.nanoTime() - (long) (answer.get(ValueLayout.JAVA_LONG, 0) * TICK));
				}
				START = start;
			} catch (Throwable e) {
				throw new IllegalStateException(e);
			}
		}

		static long time(long ticks) {
			return START + (long) (ticks * TICK);
		}
	}

	/** Knows when the graphics card finished something. The game has one semaphore for that, from start to end. */
	private static final class Card {
		private static final long TIMEOUT = 100_000_000;
		private static final LongBuffer COUNT = MemoryUtil.memAllocLong(1), SEMAPHORE = MemoryUtil.memAllocLong(1), WORK = MemoryUtil.memAllocLong(1);
		private static final VkSemaphoreWaitInfo WAIT = VkSemaphoreWaitInfo.calloc().sType$Default().semaphoreCount(1).pSemaphores(SEMAPHORE).pValues(WORK);
		private static volatile VkDevice device;
		/** The last thing that it got to do, or 0 if it is known to be done. */
		static long lastWork;
		private static long lastPicture;

		static void watch(VkDevice device, long semaphore, long work) {
			SEMAPHORE.put(0, semaphore);
			Card.device = device;
			lastWork = work;
			lastPicture = InputDelay.picture();
			DONE.watch(lastPicture, work);
		}

		/** Only for the thread that watches. */
		static boolean finished(long work) {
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
}
