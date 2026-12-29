package dev.pneumono.core;

/**
 * Finds out how long before a refresh a picture has to be ready to get on the screen. That is next to nothing in fullscreen, and up to a
 * whole refresh when Windows puts the window on the desktop first. Nobody tells, so this goes closer slowly until pictures come too late.
 * All times are in nanoseconds.
 */
final class Deadline {
	private double most;
	private double time;
	private double tooShort;
	/** Came too late with this much time left. Once can be chance. */
	private double suspect;
	private double back;
	private double trust;
	private long lastLate;
	private long last;

	/** @param step the time between two refreshes */
	void start(double step) {
		most = step * 1.25;
		time = step;
		tooShort = 0;
		suspect = -1;
		trust = 60e9;
		lastLate = last = Long.MIN_VALUE / 2;
	}

	/** How long before the refresh a picture should be ready. */
	double get() {
		return time;
	}

	/** Known to be too short. */
	double tooShort() {
		return tooShort;
	}

	/** @param left how long before its refresh a picture was ready */
	void inTime(long now, double left) {
		// One with even less time left was fast enough, so the suspect was late for another reason
		if (left < suspect) suspect = -1;
		if (tooShort > 0 && now - lastLate > trust) {
			// It may have been chance, or something changed, like a window that is in fullscreen now
			tooShort = 0;
			trust = Math.min(trust * 2, 900e9);
		}
		if (now - lastLate > 1_000_000_000L && left < time + most) time = Math.max(tooShort, time - Math.min(now - last, 100_000_000) / 250.0);
		last = now;
	}

	/** A picture was ready in time, but the screen showed it one refresh later. */
	void late(long now, double left) {
		// Many in a row: something changed, like a window that is no longer fullscreen
		back = now - lastLate < 500_000_000 ? back * 2 : 1_000_000;
		if (suspect >= 0 && Math.abs(left - suspect) < 1_000_000) {
			time = tooShort = Math.min(Math.max(left, suspect) + 200_000, most);
			suspect = -1;
		} else {
			suspect = left;
			time = Math.min(Math.max(time, Math.min(left, time) + back), most);
		}
		last = lastLate = now;
	}
}
