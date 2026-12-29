package dev.pneumono.client;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The corners of mobs and items, as the game's own buffers hold them. Writing a whole corner at once is much faster than one number at a time. */
public final class Corners {
	/** Bytes for one corner: place, color, place in the picture, overlay, light and direction. */
	public static final int WHOLE = 36;
	/** Bytes for one corner of the enchantment glint in 1.21.11: only its place, and the place in the picture. */
	public static final int GLINT = 20;
	/** Bytes for one corner of a letter: place, color, place in the picture and light. The order is another one in 26.4.1. */
	public static final int LETTER = 28;
	/** Bytes for one corner of a letter on the screen in 26.4.1: place, place in the picture and color. */
	public static final int SCREEN_LETTER = 24;

	/** The game's own buffer. */
	public interface Room {
		/** One of the sizes above if the corners in here look like that and every four make a face, otherwise 0. */
		int pneumono$corner();

		/** The address for that many corners. They have to be written right away. */
		long pneumono$room(int corners);

		/** Says that you can't see through that many of the corners. Only 1.21.11 needs to know. */
		default void pneumono$solid(int corners) {}

		/**
		 * Where to add that many faces if the graphics card can work out their corners, otherwise null. They still need
		 * {@link #pneumono$room}, but nothing has to be written there.
		 */
		default CardCorners.Mesh pneumono$mesh(int faces) {
			return null;
		}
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

	/** Where a place ends up, with the same steps as in the game. Another order could change the last digit. */
	public static float x(Matrix4f m, float x, float y, float z) {
		return m.m00() * x + (m.m10() * y + (m.m20() * z + m.m30()));
	}

	public static float y(Matrix4f m, float x, float y, float z) {
		return m.m01() * x + (m.m11() * y + (m.m21() * z + m.m31()));
	}

	public static float z(Matrix4f m, float x, float y, float z) {
		return m.m02() * x + (m.m12() * y + (m.m22() * z + m.m32()));
	}
}
