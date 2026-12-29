package dev.pneumono.core;

/**
 * The delay to the server, from what the server tells. It starts with 0 when the player joins, asks for a sign of life every 15
 * seconds, and each time moves its number only a quarter of the way to the delay that it measured. After one time it says a
 * quarter of the real delay, and it takes about two minutes until the number is right. How often it asked is known here as well,
 * so this works out what it has measured so far. Nothing is sent for that.
 */
public final class PingEstimate {
	private static final double KEPT = 0.75;
	/** After this many times the number of the server is as good as right. */
	private static final int ENOUGH = 20;
	/** A server that still says 0 after this time means it. */
	private static final long MEASURED = 60_000_000_000L;

	private long joined;
	private boolean fresh;
	private int answers;
	private long lastAnswer;
	private int told;
	private int estimate;

	/** A new connection. */
	public synchronized void connect() {
		answers = 0;
		told = estimate = 0;
	}

	/** The player is in a world of the server now, maybe of another one behind the same address. */
	public synchronized void join(long now) {
		joined = now;
		fresh = true;
		told = estimate = 0;
	}

	/** The server asked for a sign of life and gets its answer now. */
	public synchronized void answered(long now) {
		answers++;
		lastAnswer = now;
	}

	/** The server told everyone the delay of this player. {@code listed} is what the list of servers has measured, or 0. */
	public synchronized void told(int delay, long listed, long now) {
		told = delay;
		// This server has measured nothing so far. Answers from before were for another one.
		if (fresh && delay == 0) answers = 0;
		fresh = false;
		estimate = delay;
		if (delay <= 0 || answers == 0 || answers > ENOUGH) return;
		double all = delay / (1 - Math.pow(KEPT, answers));
		// The last answer can still be on its way to the server.
		if (answers > 1 && now - lastAnswer < all * 1e6) all = delay / (1 - Math.pow(KEPT, answers - 1));
		// Some servers put a delay there that is right from the start. The list of servers knows about how much it should be.
		if (listed > 0 && Math.abs(delay - listed) < Math.abs(all - listed)) return;
		estimate = (int) Math.round(all);
	}

	/** In milliseconds, or -1 while nobody knows. */
	public synchronized int get(long listed, long now) {
		if (told > 0) return estimate;
		if (told == 0 && now - joined > MEASURED) return 0;
		return listed > 0 ? (int) Math.min(listed, Integer.MAX_VALUE) : -1;
	}
}
