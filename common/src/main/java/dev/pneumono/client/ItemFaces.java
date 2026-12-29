package dev.pneumono.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.pneumono.client.platform.BlockFaces;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;

import java.util.Arrays;

/**
 * Items are made of faces with four corners, and a sword has more than fifty. The game writes them one corner at a time, and so do the mods
 * that draw faster. This writes a whole item in one go, without the faces that point away from you. Blocks that are not part of the ground,
 * like item frames, are made of the same faces. Render thread only.
 */
public final class ItemFaces {
	/** The game lights a face by the nearest of six directions. Sodium takes the way it really points. */
	private static final boolean SODIUM = FabricLoader.getInstance().isModLoaded("sodium");
	/** The step in which a direction can change after it was rounded to a byte, by Sodium or by Fabric (see {@link BlockFaces#ROUNDED}). */
	private static final float STEP = 1 / 127f;

	/** A face as the game has it, which remembers the numbers that are needed here. */
	public interface Quad {
		Face pneumono$face();
	}

	/** What never changes about a face. */
	public static final class Face {
		private final float ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz;
		/** The place of each corner in the picture. */
		private final long a, b, c, d;
		private final int tint, glow;
		/** Whether Sodium has to draw it, because it only keeps pictures moving that it draws itself. */
		private final boolean moves;
		/** Whether every pixel of its picture is either there or not. */
		private final boolean solid;
		/** The way it points, and what that is multiplied with any place on it. */
		private final float nx, ny, nz, at;
		/** Which of the six directions it takes its light from, or -1 for {@link #light}. */
		private final int side, blockSide;
		private final Vector3f light;
		/** Its number on the graphics card, and since when it has that, see {@link CardCorners#age}. */
		private int number, age = -1;

		public Face(Vector3fc a, Vector3fc b, Vector3fc c, Vector3fc d, long[] spots, TextureAtlasSprite picture, boolean solid, Direction direction, int tint, int glow) {
			ax = a.x();
			ay = a.y();
			az = a.z();
			bx = b.x();
			by = b.y();
			bz = b.z();
			cx = c.x();
			cy = c.y();
			cz = c.z();
			dx = d.x();
			dy = d.y();
			dz = d.z();
			this.a = spots[0];
			this.b = spots[1];
			this.c = spots[2];
			this.d = spots[3];
			this.tint = tint;
			this.glow = glow;
			this.solid = solid;
			moves = SODIUM && picture != null && picture.contents().isAnimated();
			Vector3f normal = normal(a, b, c);
			nx = normal.x;
			ny = normal.y;
			nz = normal.z;
			// A bent face, or one without a size, has no plane. NaN is never behind anything, so it is always kept.
			at = normal.dot(normal(c, d, a)) > 0.9999f ? normal.dot(a) : Float.NaN;

			Vector3f across = c.sub(a, new Vector3f()).cross(d.sub(b, new Vector3f()));
			across.div((float) Math.sqrt(across.lengthSquared()));
			int x = (int) (across.x * 127), y = (int) (across.y * 127), z = (int) (across.z * 127);
			boolean straight = Math.abs(x) + Math.abs(y) + Math.abs(z) == 127 && Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) == 127;
			// Blocks are left to Fabric or to the mod that draws, and those all take the way it really points.
			blockSide = straight ? Corners.side(x / 127, y / 127, z / 127) : -1;
			side = SODIUM ? blockSide : Corners.side(direction.getStepX(), direction.getStepY(), direction.getStepZ());
			light = straight ? null : SODIUM || BlockFaces.ROUNDED ? new Vector3f(x, y, z).mul(STEP) : across;
		}

		private static Vector3f normal(Vector3fc a, Vector3fc b, Vector3fc c) {
			return b.sub(a, new Vector3f()).cross(c.x() - a.x(), c.y() - a.y(), c.z() - a.z()).normalize();
		}

		public boolean moves() {
			return moves;
		}

		/** Which of the colors of the item or block it gets, or -1 for none. */
		public int tint() {
			return tint;
		}

		/** Whether the graphics card knows it. */
		private boolean known() {
			if (age == CardCorners.age()) return true;
			number = CardCorners.faces(1);
			if (number < 0) return false;
			age = CardCorners.age();
			CardCorners.corner(number, 0, ax, ay, az, a);
			CardCorners.corner(number, 1, bx, by, bz, b);
			CardCorners.corner(number, 2, cx, cy, cz, c);
			CardCorners.corner(number, 3, dx, dy, dz, d);
			CardCorners.look(number, side, blockSide, glow);
			return true;
		}
	}

	private static final int[] LIGHT = new int[6];
	private static final Vector3f TURNED = new Vector3f();
	/** The faces that come next. */
	private static Face[] faces = new Face[64];
	private static int count;

	private ItemFaces() {}

	public static boolean on() {
		return Modules.FAST_DRAWING.on() && !BackFaces.SHADERS && RenderSystem.isOnRenderThread();
	}

	/** Adds a face to the ones that come next, unless it points away and that matters. {@link BackFaces#start} comes first then. */
	public static void add(Face face, boolean culled) {
		// The faces of an item get numbers that follow each other, also those that are not in view yet.
		if (CardCorners.on) face.known();
		if (culled && BackFaces.hidden(face.nx, face.ny, face.nz, face.at)) return;
		if (count == faces.length) faces = Arrays.copyOf(faces, count * 2);
		faces[count++] = face;
	}

	/** Whether there is anything to write. */
	public static boolean any() {
		return count > 0;
	}

	/** Forgets the faces that come next. */
	public static void clear() {
		count = 0;
	}

	/** Writes the faces of an item in the same way as the game, and in the same order of steps, because another one could change the last digit. */
	public static void write(Corners.Room room, PoseStack.Pose pose, int light, int overlay, int[] tints) {
		write(room, pose, light, overlay, tints, false);
	}

	/** The same for the faces of a block. */
	public static void writeBlock(Corners.Room room, PoseStack.Pose pose, int light, int overlay, int[] tints) {
		write(room, pose, light, overlay, tints, true);
	}

	private static void write(Corners.Room room, PoseStack.Pose pose, int light, int overlay, int[] tints, boolean block) {
		Matrix4f m = pose.pose();
		Corners.light(pose.normal(), LIGHT);
		CardCorners.Mesh mesh = mesh(room);
		long to = room.pneumono$room(count * 4), rest = Corners.two(overlay, light);
		boolean solid = true;
		int part = -1, last = 0;
		for (int i = 0; i < count; i++, to += 4 * Corners.WHOLE) {
			Face f = faces[i];
			int color = ARGB.toABGR(f.tint >= 0 && f.tint < tints.length ? tints[f.tint] : -1);
			solid &= f.solid && color >>> 24 == 255;
			if (mesh != null) {
				if (part < 0 || color != last) part = CardCorners.part(m, LIGHT, last = color, overlay, light, block ? CardCorners.BLOCK : 0);
				mesh.add(f.number, part, (block ? f.blockSide : f.side) >= 0 ? 0 : turned(pose, f.light));
				continue;
			}
			long lit = f.glow == 0 ? rest : Corners.two(overlay, CardCorners.glowing(light, f.glow));
			int side = block ? f.blockSide : f.side, normal = side >= 0 ? LIGHT[side] : turned(pose, f.light);
			corner(to, m, f.ax, f.ay, f.az, f.a, color, lit, normal);
			corner(to + Corners.WHOLE, m, f.bx, f.by, f.bz, f.b, color, lit, normal);
			corner(to + 2 * Corners.WHOLE, m, f.cx, f.cy, f.cz, f.c, color, lit, normal);
			corner(to + 3 * Corners.WHOLE, m, f.dx, f.dy, f.dz, f.d, color, lit, normal);
		}
		if (solid) room.pneumono$solid(count * 4);
		CardCorners.seen += count;
		count = 0;
	}

	/** Where to add the faces that come next if the graphics card does the rest, otherwise null. */
	private static CardCorners.Mesh mesh(Corners.Room room) {
		if (!CardCorners.on) return null;
		for (int i = 0; i < count; i++) if (!faces[i].known()) return null;
		return room.pneumono$mesh(count);
	}

	private static void corner(long to, Matrix4f m, float x, float y, float z, long picture, int color, long lit, int normal) {
		MemoryUtil.memPutLong(to, Corners.two(Corners.x(m, x, y, z), Corners.y(m, x, y, z)));
		MemoryUtil.memPutLong(to + 8, Corners.two(Float.floatToRawIntBits(Corners.z(m, x, y, z)), color));
		MemoryUtil.memPutLong(to + 16, picture);
		MemoryUtil.memPutLong(to + 24, lit);
		MemoryUtil.memPutInt(to + 32, normal);
	}

	/** The same for the enchantment glint, which 1.21.11 draws once more on top of the item. The faces stay for {@link #write}. */
	public static void writeGlint(Corners.Room room, Matrix4f m) {
		CardCorners.Mesh mesh = mesh(room);
		long to = room.pneumono$room(count * 4);
		CardCorners.seen += count;
		if (mesh != null) {
			int part = CardCorners.part(m, LIGHT, 0, 0, 0, 0);
			for (int i = 0; i < count; i++) mesh.add(faces[i].number, part, 0);
			return;
		}
		for (int i = 0; i < count; i++, to += 4 * Corners.GLINT) {
			Face f = faces[i];
			glint(to, m, f.ax, f.ay, f.az, f.a);
			glint(to + Corners.GLINT, m, f.bx, f.by, f.bz, f.b);
			glint(to + 2 * Corners.GLINT, m, f.cx, f.cy, f.cz, f.c);
			glint(to + 3 * Corners.GLINT, m, f.dx, f.dy, f.dz, f.d);
		}
	}

	private static void glint(long to, Matrix4f m, float x, float y, float z, long picture) {
		MemoryUtil.memPutLong(to, Corners.two(Corners.x(m, x, y, z), Corners.y(m, x, y, z)));
		MemoryUtil.memPutFloat(to + 8, Corners.z(m, x, y, z));
		MemoryUtil.memPutLong(to + 12, picture);
	}

	private static int turned(PoseStack.Pose pose, Vector3f light) {
		pose.transformNormal(light, TURNED);
		return Corners.light(TURNED.x, TURNED.y, TURNED.z);
	}
}
