package dev.pneumono.client;

import net.fabricmc.loader.api.FabricLoader;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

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
	private static final Matrix4f INVERSE = new Matrix4f();
	private static final Vector3f EYE = new Vector3f();
	private static float side, slack;

	private BackFaces() {}

	/** Prepares for the faces of one item. False if all of them have to be drawn. */
	public static boolean start(Matrix4fc pose) {
		if (!inWorld || SHADERS || !Modules.FAST_DRAWING.on()) return false;
		float det = pose.determinant3x3();
		if (!(Math.abs(det) > 1e-12f)) return false;
		pose.invertAffine(INVERSE);
		INVERSE.getTranslation(EYE);
		side = Math.signum(det); // A mirrored item has its faces the other way round.
		float size = INVERSE.m00() * INVERSE.m00() + INVERSE.m01() * INVERSE.m01() + INVERSE.m02() * INVERSE.m02()
				+ INVERSE.m10() * INVERSE.m10() + INVERSE.m11() * INVERSE.m11() + INVERSE.m12() * INVERSE.m12()
				+ INVERSE.m20() * INVERSE.m20() + INVERSE.m21() * INVERSE.m21() + INVERSE.m22() * INVERSE.m22();
		slack = SLACK * SLACK * size;
		return true;
	}

	/** Whether both halves of the face certainly point away. */
	public static boolean hidden(Vector3fc a, Vector3fc b, Vector3fc c, Vector3fc d) {
		if (!away(a, b, c) || !away(c, d, a)) return false;
		skipped++;
		return true;
	}

	private static boolean away(Vector3fc a, Vector3fc b, Vector3fc c) {
		float ax = a.x(), ay = a.y(), az = a.z();
		float ux = b.x() - ax, uy = b.y() - ay, uz = b.z() - az, vx = c.x() - ax, vy = c.y() - ay, vz = c.z() - az;
		float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
		float behind = side * (nx * (ax - EYE.x) + ny * (ay - EYE.y) + nz * (az - EYE.z));
		return behind > 0 && behind * behind > (nx * nx + ny * ny + nz * nz) * slack;
	}
}
