package dev.pneumono.core;

/**
 * The part of the screen that something covers which changes all the time, like lines of text with numbers. Each side stays where
 * it was furthest out in the last seconds, so that what makes room for it does not jump around.
 */
public final class LastingArea {
	private static final long KEPT = 3_000_000_000L;

	private final float[] sides = new float[4];
	private final long[] reached = new long[4];
	private boolean any;

	/** Something was drawn here. */
	public void add(float left, float top, float right, float bottom, long now) {
		boolean fresh = !shown(now);
		any = true;
		side(0, left, -1, fresh, now);
		side(1, top, -1, fresh, now);
		side(2, right, 1, fresh, now);
		side(3, bottom, 1, fresh, now);
	}

	private void side(int i, float at, int out, boolean fresh, long now) {
		if (!fresh && (at - sides[i]) * out < 0 && now - reached[i] < KEPT) return;
		sides[i] = at;
		reached[i] = now;
	}

	/** False if nothing was drawn for a while. */
	public boolean shown(long now) {
		if (!any) return false;
		for (long time : reached) if (now - time < KEPT) return true;
		return any = false;
	}

	public float left() { return sides[0]; }
	public float top() { return sides[1]; }
	public float right() { return sides[2]; }
	public float bottom() { return sides[3]; }
}
