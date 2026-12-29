package dev.pneumono.test;

import java.util.Arrays;

/** How old the newest mouse reading is when the game starts to draw, and how long frames take. Both run on the render thread. */
public final class MouseAge {
	private static final long[] LENGTHS = new long[60];

	private static long read;
	private static long drawn;
	private static long total;
	private static int frames;

	private MouseAge() {}

	public static void onRead() {
		read = System.nanoTime();
	}

	public static void onDraw() {
		long now = System.nanoTime();
		LENGTHS[frames % LENGTHS.length] = now - drawn;
		drawn = now;
		if (read == 0) return;
		total += now - read;
		frames++;
	}

	/** Average in milliseconds since the last call. */
	static double take() {
		double average = frames == 0 ? Double.NaN : total / 1e6 / frames;
		total = 0;
		frames = 0;
		return average;
	}

	/** How long the last frames took in milliseconds, without the ones where the machine had something else to do. */
	static double frame() {
		return Arrays.stream(LENGTHS).sorted().toArray()[LENGTHS.length / 2] / 1e6;
	}
}
