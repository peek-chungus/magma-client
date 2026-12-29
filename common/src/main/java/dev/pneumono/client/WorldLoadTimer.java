package dev.pneumono.client;

/** Times a world load from the Create button (or opening a saved world) until the loading screen closes. */
public final class WorldLoadTimer {
	private static long start;
	private static long serverStart;
	private static double lastSeconds;

	private WorldLoadTimer() {}

	public static void clickedCreate() {
		start = System.nanoTime();
	}

	/** Back on the Create World screen, for example after saying no to a warning. */
	public static void cancelled() {
		start = 0;
	}

	public static void serverStarting() {
		serverStart = System.nanoTime();
		if (start == 0) start = serverStart;
	}

	public static void playable() {
		if (start == 0) return;
		long now = System.nanoTime();
		lastSeconds = (now - start) / 1e9;
		PneumonoClient.LOGGER.info("World load: {} s in total, {} s after the server started", String.format("%.2f", lastSeconds), String.format("%.2f", (now - serverStart) / 1e9));
		start = 0;
	}

	public static boolean running() {
		return start != 0;
	}

	public static double lastSeconds() {
		return lastSeconds;
	}
}
