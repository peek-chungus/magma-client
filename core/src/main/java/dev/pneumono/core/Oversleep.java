package dev.pneumono.core;

/** Learns how late this system wakes programs up, to know how much of a wait can be slept. Times are in nanoseconds. */
public final class Oversleep {
	private static final long MIN_MARGIN = 300_000;
	private static final long MAX_MARGIN = 2_000_000;

	private double average;

	/** How much of a wait to sleep. Zero means that it is too short for the system's sleep timer. */
	public long sleepTime(long wait) {
		return Math.max(0, wait - Math.min(MAX_MARGIN, (long) average + MIN_MARGIN));
	}

	/** Waking early, because of input, says nothing about how late it can get. */
	public void slept(long asked, long actual) {
		if (actual >= asked) average += (Math.min(actual - asked, MAX_MARGIN) - average) * 0.1;
	}
}
