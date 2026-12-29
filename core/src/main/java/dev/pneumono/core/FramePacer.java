package dev.pneumono.core;

/**
 * Decides when the next frame may start under an FPS limit. It keeps to a fixed rhythm: a frame that starts a little late
 * does not push back every frame after it, and one that is late by up to a whole frame is made up for. Times are in nanoseconds.
 */
public final class FramePacer {
	private final Oversleep oversleep = new Oversleep();
	private long last;
	private long target;

	/** Returns the time the next frame should start. */
	public long begin(long now, int fps) {
		long frame = 1_000_000_000L / fps;
		target = last + frame;
		if (last == 0 || now - target > frame) {
			// The game cannot keep up with the limit, so there is no rhythm to keep.
			last = now;
			target = now;
		}
		return Math.max(now, target);
	}

	/** How long it is safe to sleep at this moment. Zero means the rest is too short for the system's sleep timer. */
	public long sleepTime(long now) {
		return oversleep.sleepTime(target - now);
	}

	public void slept(long asked, long actual) {
		oversleep.slept(asked, actual);
	}

	public void end() {
		last = target;
	}
}
