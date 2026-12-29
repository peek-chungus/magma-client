package dev.pneumono.core;

import java.util.Arrays;

/**
 * Says how long a list of everything in view stays good. Making that list is a search through all loaded parts of the
 * world, and the drawing mods repeat it for every frame in which you move or turn. Here it is made for a view that is a
 * little wider than yours, and kept until you have moved about half a block or turned about a degree. Nothing can be
 * missing on screen, because the list is only kept while all of your view lies inside the wider one.
 *
 * <p>A view is a projection times a rotation, column by column, as OpenGL has it. Only one thread may use an object of this.
 */
public final class KeptView {
	public enum Step {
		/** The last list still has everything in view. */
		KEEP,
		/** A new list is needed, for {@link #wide}. */
		WIDE,
		/** A new list is needed, for just what is in view. */
		EXACT
	}

	/** How much wider the list is made: in blocks, and as the slope of one degree. */
	public static final float MOVE = 0.5f;
	private static final float TURN = 0.01745506f;
	/** After this many nanoseconds without moving, the list is made once more, without anything that is not in view. */
	private static final long REST = 100_000_000;
	/** The sides of a view: left, right, bottom, top, near and far. */
	private static final int SIDES = 6;

	/** The wider view. Valid after a step said so. */
	public final float[] wide = new float[16];
	/** How often each step was taken so far. */
	public final int[] steps = new int[Step.values().length];

	/** For each side, four numbers a to d. A place is on the inner side if {@code a * x + b * y + c * z + d >= 0}. */
	private final float[] sides = new float[SIDES * 4];
	private final float[] last = new float[16], next = new float[16];
	private double lastX, lastY, lastZ, madeX, madeY, madeZ;
	private long madePlace, movedAt;
	private int madeState;
	/** How the last list was made, or null if there is none. */
	private Step made;

	/**
	 * What to do in this frame. The list must be made whenever this says so.
	 *
	 * @param view what the player sees
	 * @param x where the eyes are, like {@code y} and {@code z}
	 * @param place the part of the world that the search starts from
	 * @param state anything else that the list depends on
	 * @param wanted whether a new list is needed in any case
	 * @param now the time in nanoseconds
	 */
	public Step step(float[] view, double x, double y, double z, long place, int state, boolean wanted, long now) {
		boolean still = x == lastX && y == lastY && z == lastZ && Arrays.equals(view, last);
		if (!still) movedAt = now;
		boolean resting = now - movedAt >= REST;
		boolean good = made != null && !wanted && place == madePlace && state == madeState && (made == Step.EXACT ? still
				: !resting && holds(view, (float) (x - madeX), (float) (y - madeY), (float) (z - madeZ)));
		Step step = good ? Step.KEEP : resting || !lasts(view, x, y, z) ? Step.EXACT : Step.WIDE;
		if (!good) {
			made = step;
			madePlace = place;
			madeState = state;
			madeX = x;
			madeY = y;
			madeZ = z;
		}
		System.arraycopy(view, 0, last, 0, 16);
		lastX = x;
		lastY = y;
		lastZ = z;
		steps[step.ordinal()]++;
		return step;
	}

	/** Forgets the last list. True if it was a wide one, so that the next has to be made even if nothing moves. */
	public boolean forget() {
		boolean wide = made == Step.WIDE;
		made = null;
		return wide;
	}

	/** Prepares the wider view. False if a list for it would be of no use, because the next frame leaves it already. */
	private boolean lasts(float[] view, double x, double y, double z) {
		if (!widen(view)) return false;
		for (int i = 0; i < 16; i++) next[i] = 2 * view[i] - last[i]; // If the player goes on like this.
		return holds(next, (float) (x - lastX), (float) (y - lastY), (float) (z - lastZ));
	}

	private boolean widen(float[] view) {
		float across = wider(view, 0), up = wider(view, 1);
		if (!onlyTurned(view) || !(across > 0 && up > 0)) return false;
		for (int i = 0; i < 16; i += 4) {
			wide[i] = view[i] * across;
			wide[i + 1] = view[i + 1] * up;
			wide[i + 2] = view[i + 2] * 0.5f; // Moves the near side closer and the far side away.
			wide[i + 3] = view[i + 3];
		}
		float back = 0;
		for (int side = 0; side < SIDES; side++) {
			int row = side >> 1, at = side * 4;
			float sign = (side & 1) == 0 ? 1 : -1;
			for (int i = 0; i < 4; i++) sides[at + i] = wide[i * 4 + 3] + sign * wide[i * 4 + row];
			back = Math.max(back, MOVE * length(sides[at], sides[at + 1], sides[at + 2]) - sides[at + 3]);
		}
		// Moves all sides outwards, by at least that many blocks.
		wide[15] += back;
		for (int side = 0; side < SIDES; side++) sides[side * 4 + 3] += back;
		return true;
	}

	/** How much smaller a row has to get for a view that is a degree wider on both sides. Not above 0 if that can't be. */
	private static float wider(float[] view, int row) {
		float slope = length(view[3], view[7], view[11]) / length(view[row], view[row + 4], view[row + 8]);
		return slope * (1 - slope * TURN) / (slope + TURN);
	}

	/**
	 * Whether everything in this view is also in the wide one. The eyes have moved that far since then. Straight ahead, the view would stay
	 * inside for longer than half a block, but land at the edge of the view distance comes into reach.
	 */
	private boolean holds(float[] view, float x, float y, float z) {
		if (!(length(x, y, z) <= MOVE) || !onlyTurned(view)) return false;
		float ax = view[0], ay = view[4], az = view[8], ux = view[1], uy = view[5], uz = view[9], fx = view[3], fy = view[7], fz = view[11];
		// The four edges of the view point to front + across + up, with any of the last two turned around.
		float frontX = ay * uz - az * uy, frontY = az * ux - ax * uz, frontZ = ax * uy - ay * ux;
		float acrossX = uy * fz - uz * fy, acrossY = uz * fx - ux * fz, acrossZ = ux * fy - uy * fx;
		float upX = fy * az - fz * ay, upY = fz * ax - fx * az, upZ = fx * ay - fy * ax;
		float mirrored = Math.signum(fx * frontX + fy * frontY + fz * frontZ);
		if (mirrored == 0) return false;
		for (int i = 0; i < SIDES * 4; i += 4) {
			float a = sides[i], b = sides[i + 1], c = sides[i + 2];
			if (!(a * x + b * y + c * z + sides[i + 3] >= 0)) return false;
			float front = mirrored * (a * frontX + b * frontY + c * frontZ);
			if (!(front >= Math.abs(a * acrossX + b * acrossY + c * acrossZ) + Math.abs(a * upX + b * upY + c * upZ))) return false;
		}
		return true;
	}

	/** Whether the eyes are where the view starts. */
	private static boolean onlyTurned(float[] view) {
		return view[12] == 0 && view[13] == 0 && view[15] == 0;
	}

	private static float length(float x, float y, float z) {
		return (float) Math.sqrt(x * x + y * y + z * z);
	}
}
