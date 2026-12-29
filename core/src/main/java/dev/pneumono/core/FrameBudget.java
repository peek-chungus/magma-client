package dev.pneumono.core;

/**
 * The time that extra work may take in one frame. A pile of small jobs that all come at once then takes a bit of several frames,
 * instead of stopping the picture until the last one is done. Times are in nanoseconds.
 */
public final class FrameBudget {
	private final int share;
	private final long least;
	private final long most;
	private long end;
	private boolean first;

	/** Allows one part in {@code share} of a frame, but never less than {@code least} or more than {@code most}. */
	public FrameBudget(int share, long least, long most) {
		this.share = share;
		this.least = least;
		this.most = most;
	}

	/** Slow frames get more time. A computer that makes 60 of them a second would otherwise fall behind on the work. */
	public void start(long now, long lastFrame) {
		end = now + Math.clamp(lastFrame / share, least, most);
		first = true;
	}

	/** Whether there is time for another job. The first one always goes, so the pile always gets smaller. */
	public boolean allows(long now) {
		if (first) {
			first = false;
			return true;
		}
		return now - end < 0;
	}
}
