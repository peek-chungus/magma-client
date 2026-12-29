package dev.pneumono.core;

/**
 * Decides when the next frame may start under an FPS limit. It keeps to a fixed rhythm: a frame that starts a little late
 * does not push back every frame after it. Times are in nanoseconds.
 */
public final class FramePacer {
	private static final long MIN_MARGIN = 300_000;
	private static final long MAX_MARGIN = 2_000_000;

	private long last;
	private long target;
	private double oversleep;

	/** Returns the time the next frame should start. */
	public long begin(long now, int fps) {
		target = last + 1_000_000_000L / fps;
		if (last == 0 || target <= now) {
			// The game cannot keep up with the limit, so there is no rhythm to keep.
			last = now;
			target = now;
		}
		return target;
	}

	/** How long it is safe to sleep at this moment. Zero means the rest is too short for the system's sleep timer. */
	public long sleepTime(long now) {
		return Math.max(0, target - now - margin());
	}

	/** Learns how late this system wakes programs up. Waking early, because of input, says nothing about that. */
	public void slept(long asked, long actual) {
		if (actual >= asked) oversleep += (Math.min(actual - asked, MAX_MARGIN) - oversleep) * 0.1;
	}

	public void end() {
		last = target;
	}

	private long margin() {
		return Math.min(MAX_MARGIN, (long) oversleep + MIN_MARGIN);
	}
}
