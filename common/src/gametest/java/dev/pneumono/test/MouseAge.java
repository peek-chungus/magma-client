package dev.pneumono.test;

/** How old the newest mouse reading is when the game starts to draw. Both run on the render thread. */
public final class MouseAge {
	private static long read;
	private static long total;
	private static int frames;

	private MouseAge() {}

	public static void onRead() {
		read = System.nanoTime();
	}

	public static void onDraw() {
		if (read == 0) return;
		total += System.nanoTime() - read;
		frames++;
	}

	/** Average in milliseconds since the last call. */
	static double take() {
		double average = frames == 0 ? Double.NaN : total / 1e6 / frames;
		total = 0;
		frames = 0;
		return average;
	}
}
