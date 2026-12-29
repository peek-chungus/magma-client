package dev.pneumono.client;

import org.joml.Matrix3f;
import org.joml.Vector3f;

/** The corners of mobs and items, as the game's own buffers hold them. Writing a whole corner at once is much faster than one number at a time. */
public final class Corners {
	/** Bytes for one corner: place, color, place in the picture, overlay, light and direction. */
	public static final int WHOLE = 36;
	/** Bytes for one corner of the enchantment glint in 1.21.11: only its place, and the place in the picture. */
	public static final int GLINT = 20;

	/** The game's own buffer. */
	public interface Room {
		/** {@link #WHOLE} or {@link #GLINT} if the corners in here look like that and every four make a face, otherwise 0. */
		int pneumono$corner();

		/** The address for that many corners. They have to be written right away. */
		long pneumono$room(int corners);
	}

	private static final Vector3f COLUMN = new Vector3f();

	private Corners() {}

	/** How something catches the light that looks west, east, down, up, north or south before it is turned. */
	public static void light(Matrix3f turn, int[] light) {
		for (int axis = 0; axis < 3; axis++) {
			turn.getColumn(axis, COLUMN).normalize();
			light[axis * 2] = light(-COLUMN.x, -COLUMN.y, -COLUMN.z);
			light[axis * 2 + 1] = light(COLUMN.x, COLUMN.y, COLUMN.z);
		}
	}

	/** Where something looks that points this way, in the order of {@link #light(Matrix3f, int[])}. */
	public static int side(int x, int y, int z) {
		return x != 0 ? (x + 1) / 2 : y != 0 ? 2 + (y + 1) / 2 : 4 + (z + 1) / 2;
	}

	public static int light(float x, float y, float z) {
		return (int) (x * 127) & 255 | ((int) (y * 127) & 255) << 8 | ((int) (z * 127) & 255) << 16;
	}

	/** Two numbers in the order in which the graphics card reads them. */
	public static long two(float first, float second) {
		return two(Float.floatToRawIntBits(first), Float.floatToRawIntBits(second));
	}

	public static long two(int first, int second) {
		return Integer.toUnsignedLong(first) | (long) second << 32;
	}
}
