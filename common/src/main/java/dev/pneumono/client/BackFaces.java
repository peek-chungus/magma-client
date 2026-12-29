package dev.pneumono.client;

import net.fabricmc.loader.api.FabricLoader;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * Finds the faces of an item in the world that point away from you. The graphics card never shows those, so preparing
 * them is wasted work. Render thread only.
 */
public final class BackFaces {
	/** View bobbing moves the eye a little without telling us, so faces seen almost edge-on are always kept. In blocks. */
	private static final float SLACK = 0.25f;
	/** Shader mods also draw the world as the sun sees it, so with one of them every face is kept. */
	public static final boolean SHADERS = FabricLoader.getInstance().isModLoaded("iris") || FabricLoader.getInstance().isModLoaded("beryl");

	/** Set while the world itself is drawn, when item positions are relative to the eye. Not for the hand or menus. */
	public static boolean inWorld;
	/** How many faces were left out so far. Only the test reads it. */
	public static int skipped;
	/** Where the eye is, as the last thing sees it. */
	public static final Vector3f EYE = new Vector3f();
	/** {@link #SLACK} as the last thing sees it. */
	public static float slack;
	/** Whether the last thing is mirrored, so that its faces are the other way round. */
	public static boolean mirrored;

	private BackFaces() {}

	/** Prepares for the faces of one thing. False if all of them have to be drawn. */
	public static boolean start(Matrix4fc pose) {
		if (!inWorld || SHADERS || !Modules.FAST_DRAWING.on() || PackShaders.replaced()) return false;
		// The way back, where the eye is at 0, 0, 0. This runs for every part of a body, and JOML needs almost twice as long for it.
		float ax = pose.m00(), ay = pose.m01(), az = pose.m02(), bx = pose.m10(), by = pose.m11(), bz = pose.m12(), cx = pose.m20(), cy = pose.m21(), cz = pose.m22();
		float ux = by * cz - bz * cy, uy = bz * cx - bx * cz, uz = bx * cy - by * cx;
		float vx = cy * az - cz * ay, vy = cz * ax - cx * az, vz = cx * ay - cy * ax;
		float wx = ay * bz - az * by, wy = az * bx - ax * bz, wz = ax * by - ay * bx;
		float det = ax * ux + ay * uy + az * uz;
		if (!(Math.abs(det) > 1e-12f)) return false;
		float x = pose.m30(), y = pose.m31(), z = pose.m32(), back = -1 / det;
		EYE.set((ux * x + uy * y + uz * z) * back, (vx * x + vy * y + vz * z) * back, (wx * x + wy * y + wz * z) * back);
		mirrored = det < 0;
		slack = SLACK * Math.abs(back) * (float) Math.sqrt(ux * ux + uy * uy + uz * uz + vx * vx + vy * vy + vz * vz + wx * wx + wy * wy + wz * wz);
		return true;
	}

	/** Whether a face of that thing certainly points away. It points to x, y and z, and that multiplied with any place on it is {@code at}. */
	public static boolean hidden(float x, float y, float z, float at) {
		float behind = at - (x * EYE.x + y * EYE.y + z * EYE.z);
		if (!((mirrored ? -behind : behind) > slack)) return false;
		skipped++;
		return true;
	}
}
