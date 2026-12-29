package dev.pneumono.client;

import dev.pneumono.client.platform.Game;
import dev.pneumono.core.LastMoment;
import dev.pneumono.core.LateStart;
import dev.pneumono.core.Oversleep;
import net.minecraft.client.Minecraft;

import java.util.concurrent.locks.LockSupport;

/**
 * With VSync, or when the graphics card is the slow part, every frame has to wait for something. Minecraft reads the mouse and waits after
 * that. This waits first, so that pictures show newer mouse movement. Ticks stay where they are, and so does everything they send.
 */
public final class InputDelay {
	/** Knows when pictures get on the screen, and tells with {@link #done} and {@link #shown}. */
	public interface Screen {
		/** Called a few times per frame, for what has to be asked. */
		void look();

		/** Waits until another picture may stand in line, where the game doesn't do that itself. */
		default void waitForPlace() {}

		/** What the monitor states, or 0. */
		default float refreshRate() {
			return Game.refreshRate();
		}
	}

	private static final LastMoment PLAN = new LastMoment();
	private static final LateStart START = new LateStart();
	private static final Oversleep OVERSLEEP = new Oversleep();

	private static Screen screen;
	private static boolean planning;
	private static float rate;
	private static long nextLook;
	/** Number of the picture that the game works on. */
	private static long picture = 1;
	private static boolean heldBack;
	/** How long the game has waited since it read the mouse, and how much of that was before this frame. */
	private static long waited;
	private static long waitedBefore;
	/** How much of it was in line, and when that ended. */
	private static long inLine;
	private static long ready;
	private static long readings;

	private InputDelay() {}

	/** The window has a new line of pictures. @param known null if nobody can tell when they get on the screen */
	public static void screen(Screen known) {
		screen = known;
		planning = false;
	}

	/** Whether frames follow the rhythm of a screen. */
	public static boolean planning() {
		return planning;
	}

	/** Whether this screen should tell when pictures are done and shown. */
	public static boolean asks(Screen one) {
		return planning && screen == one;
	}

	/** The game is about to begin a frame. Returns whether it waited. */
	public static boolean beforeFrame() {
		boolean held = heldBack;
		heldBack = false;
		if (screen != null) screen.waitForPlace();
		waitedBefore = waited;
		long now = System.nanoTime();
		boolean plan = screen != null && Modules.LOW_LATENCY.on() && vsync();
		if (plan && (!planning || !PLAN.on() && now - nextLook > 0)) {
			nextLook = now + 2_000_000_000;
			float current = screen.refreshRate();
			if (!planning || current != rate) {
				rate = current;
				if (rate > 0) PLAN.start(1e9 / rate);
			}
		}
		planning = plan && rate > 0;
		if (!planning) return false;
		screen.look();
		return sleepUntil(PLAN.begin(picture, now, held));
	}

	/** A benchmark runs without VSync, whatever the player has set. */
	private static boolean vsync() {
		return Minecraft.getInstance().options.enableVsync().get() && !Benchmark.running();
	}

	/** An FPS limit made the game wait this long. */
	public static void limited(long nanos) {
		heldBack = nanos > 200_000;
	}

	/** The game has waited for the screen or the graphics card since this time, and that is over now. */
	public static void waited(long since) {
		waited += System.nanoTime() - since;
	}

	/**
	 * The same, but for a picture that the graphics card worked on while it already had the next one. Only such a wait gets shorter when the
	 * next frame reads the mouse later. Some drivers also wait until the newest picture is done, and that takes just as long after a pause.
	 */
	public static void waitedInLine(long since) {
		ready = System.nanoTime();
		inLine += ready - since;
		waited += ready - since;
	}

	/** How many times the game has read the mouse. The graphics card gets the work for a picture after that. */
	public static long readings() {
		return readings;
	}

	/** The game is about to read the mouse. @param playing whether that turns the camera */
	public static void beforeMouse(boolean playing) {
		if (planning) {
			screen.look();
			if (sleepUntil(PLAN.mouse(System.nanoTime(), waited - waitedBefore, playing))) screen.look();
		} else if (playing && !vsync()) {
			sleepUntil(ready + START.next(inLine, Frames.length()));
		}
		waited = inLine = 0;
		readings++;
	}

	/** Number of the picture that the game works on. */
	public static long picture() {
		return picture;
	}

	/** The graphics card is about to get the work for the picture. @param image which of the window's images it draws on */
	public static void sent(int image) {
		if (!planning) return;
		screen.look();
		PLAN.sent(picture, System.nanoTime(), image);
	}

	/** The screen gets the picture. The game works on the next one from now on. */
	public static void handedOver() {
		picture++;
	}

	/** The graphics card finished a picture. */
	public static void done(long picture, long time) {
		PLAN.done(picture, time);
	}

	/** The screen shows a picture since this time. */
	public static void shown(long picture, long time) {
		PLAN.shown(picture, time);
	}

	/** For tests and logs. */
	public static String describe() {
		return planning ? PLAN.toString() : "nobody knows when pictures are shown";
	}

	/** Waits until exactly this time. Returns false if it is over already. */
	public static boolean sleepUntil(long time) {
		boolean slept = false;
		for (long left; (left = time - System.nanoTime()) > 0; slept = true) {
			long sleep = OVERSLEEP.sleepTime(left);
			if (sleep > 0) {
				long start = System.nanoTime();
				LockSupport.parkNanos(sleep);
				OVERSLEEP.slept(sleep, System.nanoTime() - start);
			} else {
				Thread.onSpinWait();
			}
		}
		return slept;
	}
}
