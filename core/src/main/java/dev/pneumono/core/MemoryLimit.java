package dev.pneumono.core;

/**
 * Decides how full Java's memory should get before it cleans up. Left alone, ZGC waits until nearly everything it may take is full, no
 * matter how little the game needs. This leaves room for what the game keeps, and for what it throws away in a few seconds, so that
 * cleaning up stays rare. Sizes are in bytes.
 */
public final class MemoryLimit {
	private static final long MB = 1 << 20;
	/** Java moves things to an empty place while it cleans up. */
	private static final long ROOM_TO_MOVE = 96 * MB;
	private static final long LEAST_ROOM = 256 * MB;
	/** After this time, a burst of new things counts half. */
	private static final double FORGET_SECONDS = 10;
	/** How much of the limit goes away per second when less is needed. */
	private static final double SHRINK = 0.03;

	private final long most;
	private final double secondsBetween;
	private final long mostRoom;
	/** What was left after each of the last times. */
	private final long[] left = new long[3];
	private int times;
	private long limit;
	private long usedBefore = -1;
	private double perSecond;

	/**
	 * @param first the limit until Java has cleaned up once
	 * @param most what Java may take at all
	 * @param secondsBetween how long the room should last until Java has to clean up again
	 * @param mostRoom but never more room than this
	 */
	public MemoryLimit(long first, long most, double secondsBetween, long mostRoom) {
		this.most = most;
		this.secondsBetween = secondsBetween;
		this.mostRoom = Math.max(LEAST_ROOM, mostRoom);
		limit = Math.min(first, most);
	}

	/**
	 * Call this a few times per second.
	 *
	 * @param used what is in memory now, with everything that can be thrown away
	 * @param cleanedUp whether Java has cleaned up since the last call
	 * @param seconds the time since the last call
	 * @return the new limit
	 */
	public long next(long used, boolean cleanedUp, double seconds) {
		perSecond *= Math.pow(0.5, seconds / FORGET_SECONDS);
		if (!cleanedUp && usedBefore >= 0 && seconds > 0) perSecond = Math.max(perSecond, (used - usedBefore) / seconds);
		usedBefore = used;
		if (cleanedUp) left[times++ % left.length] = used;
		if (times == 0) return limit;
		long wanted = Math.min(most, kept() * 9 / 8 + ROOM_TO_MOVE + Math.clamp((long) (perSecond * secondsBetween), LEAST_ROOM, mostRoom));
		// Up at once, because Java cleans up without a break when there is too little room. Down slowly, because the need often comes back.
		limit = wanted > limit ? wanted : Math.max(wanted, (long) (limit * (1 - Math.min(1, SHRINK * seconds))));
		return limit;
	}

	/** The least of the last times. The game goes on while Java cleans up, so a burst of new things can look like something it keeps. */
	private long kept() {
		long least = left[0];
		for (int i = 1; i < Math.min(times, left.length); i++) least = Math.min(least, left[i]);
		return least;
	}
}
