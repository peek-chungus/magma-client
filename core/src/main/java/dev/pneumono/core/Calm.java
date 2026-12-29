package dev.pneumono.core;

/**
 * Knows whether the game has run smoothly for a while, which is the time for work that can wait. After something has stopped the
 * game, such as a new world, it runs all the ticks it missed at once. Extra work would make it stand still even longer then, and a
 * server can see that. Times are in nanoseconds.
 */
public final class Calm {
	private final long longFrame;
	private final long wait;
	private boolean started;
	private long lastFrame;
	private long since;

	/** Calm begins {@code wait} after the last frame that took longer than {@code longFrame}. */
	public Calm(long longFrame, long wait) {
		this.longFrame = longFrame;
		this.wait = wait;
	}

	/** A frame is done. */
	public void frame(long now) {
		if (!started || now - lastFrame > longFrame) since = now;
		started = true;
		lastFrame = now;
	}

	/** The frame that is going on counts too, so this says no as soon as that one takes too long. */
	public boolean at(long now) {
		return started && now - lastFrame <= longFrame && now - since >= wait;
	}
}
