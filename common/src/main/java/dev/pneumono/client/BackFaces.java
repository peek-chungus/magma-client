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
	/** A face that remembers its plane. */
	public interface Face {
		Plane pneumono$plane();
	}

	/** Where a face is and which way it points. */
	public static final class Plane {
		private final Vector3f normal;
		private final float at;

		public Plane(Vector3fc a, Vector3fc b, Vector3fc c, Vector3fc d) {
			normal = normal(a, b, c);
			// A bent face, or one without a size, has no plane. NaN is never behind anything, so it is always kept.
			at = normal.dot(normal(c, d, a)) > 0.9999f ? normal.dot(a) : Float.NaN;
		}

		private static Vector3f normal(Vector3fc a, Vector3fc b, Vector3fc c) {
			return b.sub(a, new Vector3f()).cross(c.x() - a.x(), c.y() - a.y(), c.z() - a.z()).normalize();
		}
	}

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
	private static final Matrix4f INVERSE = new Matrix4f();

	private BackFaces() {}

	/** Prepares for the faces of one thing. False if all of them have to be drawn. */
	public static boolean start(Matrix4fc pose) {
		if (!inWorld || SHADERS || !Modules.FAST_DRAWING.on() || PackShaders.replaced()) return false;
		float det = pose.determinant3x3();
		if (!(Math.abs(det) > 1e-12f)) return false;
		pose.invertAffine(INVERSE);
		INVERSE.getTranslation(EYE);
		mirrored = det < 0;
		slack = SLACK * (float) Math.sqrt(INVERSE.m00() * INVERSE.m00() + INVERSE.m01() * INVERSE.m01() + INVERSE.m02() * INVERSE.m02()
				+ INVERSE.m10() * INVERSE.m10() + INVERSE.m11() * INVERSE.m11() + INVERSE.m12() * INVERSE.m12()
				+ INVERSE.m20() * INVERSE.m20() + INVERSE.m21() * INVERSE.m21() + INVERSE.m22() * INVERSE.m22());
		return true;
	}

	/** Whether a face of that thing certainly points away. */
	public static boolean hidden(Plane face) {
		float behind = face.at - face.normal.dot(EYE);
		if (!((mirrored ? -behind : behind) > slack)) return false;
		skipped++;
		return true;
	}
}
