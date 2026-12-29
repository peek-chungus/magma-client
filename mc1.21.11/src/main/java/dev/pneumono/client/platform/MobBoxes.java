package dev.pneumono.client.platform;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.BackFaces;
import dev.pneumono.client.Modules;
import dev.pneumono.client.mixin.SpriteCoordinateExpanderAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SpriteCoordinateExpander;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.util.List;
import java.util.Set;

/**
 * Mobs, players and chests are made of boxes. VulkanMod writes all six sides of every box, one number at a time. This writes a whole
 * corner at once, and leaves out the sides that you can't see. Render thread only.
 */
public final class MobBoxes {
	/** Sodium has a fast way of its own, and Beryl also draws mobs as the sun sees them. */
	public static final boolean ON = FabricLoader.getInstance().isModLoaded("vulkanmod") && !BackFaces.SHADERS;
	/** Bytes for one corner: place, color, place in the picture, overlay, light, direction. */
	public static final int CORNER = 36;

	/** Where the corners go: the game's own buffer. */
	public interface Room {
		/** Whether the corners of mobs fit in. */
		boolean pneumono$forMobs();

		/** The address for that many corners. */
		long pneumono$room(int corners);

		/** What you can't see, or null if nobody knows. */
		Unseen pneumono$unseen();

		void pneumono$unseen(Unseen unseen);
	}

	/**
	 * Which sides of a box you can't see. If the graphics card itself drops the sides that point away, it is those. If it draws both
	 * sides of everything, they show through the holes in the picture, so then the picture says what is solid.
	 */
	public record Unseen(boolean dropped, MobPicture picture) {
		private static final Unseen NOTHING = new Unseen(false, null), AWAY = new Unseen(true, null);
		/** These throw away pixels that show nothing, and what is solid covers what is behind it. */
		private static final Set<RenderPipeline> BOTH_SIDES = Set.of(RenderPipelines.ENTITY_CUTOUT_NO_CULL, RenderPipelines.ENTITY_CUTOUT_NO_CULL_Z_OFFSET,
				RenderPipelines.ENTITY_TRANSLUCENT, RenderPipelines.ARMOR_CUTOUT_NO_CULL);

		public static Unseen of(RenderType type) {
			if (!ON) return NOTHING;
			if (type.pipeline().isCull()) return type.pipeline().getVertexShader().getNamespace().equals("minecraft") ? AWAY : NOTHING;
			MobPicture picture = BOTH_SIDES.contains(type.pipeline()) ? MobPicture.of(type) : null;
			return picture == null ? NOTHING : new Unseen(false, picture);
		}
	}

	/** A box that remembers its shape. */
	public interface Box {
		Shape pneumono$shape();
	}

	/** What never changes about a box. */
	public static final class Shape {
		final float x0, y0, z0, x1, y1, z1;
		/** The way each side looks: west, east, down, up, north or south. */
		final int[] side;
		/** The four corners of each side. Bit 0 means east, bit 1 up and bit 2 south. */
		final int[] corner;
		/** Where they are in the picture, with u in the lower half and v in the upper half. */
		final long[] spot;
		/** Less than half a pixel thick. Its two sides can flicker through each other, so it keeps both. */
		final boolean thin;
		/** Whether this is a box as the game makes them. Mods could make others. */
		final boolean known;

		public Shape(ModelPart.Cube box) {
			float[] low = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, high = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
			for (ModelPart.Polygon polygon : box.polygons) {
				for (ModelPart.Vertex vertex : polygon.vertices()) {
					float[] at = {vertex.worldX(), vertex.worldY(), vertex.worldZ()};
					for (int axis = 0; axis < 3; axis++) {
						low[axis] = Math.min(low[axis], at[axis]);
						high[axis] = Math.max(high[axis], at[axis]);
					}
				}
			}
			x0 = low[0];
			y0 = low[1];
			z0 = low[2];
			x1 = high[0];
			y1 = high[1];
			z1 = high[2];
			thin = Math.min(x1 - x0, Math.min(y1 - y0, z1 - z0)) < 1 / 32f;
			int sides = box.polygons.length;
			side = new int[sides];
			corner = new int[sides * 4];
			spot = new long[sides * 4];
			boolean good = box.getClass() == ModelPart.Cube.class;
			for (int i = 0; i < sides && good; i++) good = read(i, box.polygons[i]);
			known = good;
		}

		private boolean read(int i, ModelPart.Polygon polygon) {
			if (polygon.vertices().length != 4) return false;
			int x = Math.round(polygon.normal().x()), y = Math.round(polygon.normal().y()), z = Math.round(polygon.normal().z());
			if (Math.abs(x) + Math.abs(y) + Math.abs(z) != 1 || polygon.normal().lengthSquared() != 1) return false;
			side[i] = x != 0 ? (x + 1) / 2 : y != 0 ? 2 + (y + 1) / 2 : 4 + (z + 1) / 2;
			for (int j = 0; j < 4; j++) {
				ModelPart.Vertex vertex = polygon.vertices()[j];
				int bits = end(vertex.worldX(), x0, x1) | end(vertex.worldY(), y0, y1) << 1 | end(vertex.worldZ(), z0, z1) << 2;
				if (bits < 0) return false;
				corner[i * 4 + j] = bits;
				spot[i * 4 + j] = two(vertex.u(), vertex.v());
				// Each side has to be where it says, or it would be left out at the wrong time.
				if (!thin && (bits >> side[i] / 2 & 1) != side[i] % 2) return false;
			}
			if (thin) return true;
			Vector3f a = place(polygon, 0), out = place(polygon, 1).sub(a).cross(place(polygon, 2).sub(a));
			return out.dot(x, y, z) > 0; // The way round that the graphics card takes for the outside.
		}

		private static int end(float at, float low, float high) {
			return at == low ? 0 : at == high ? 1 : -8;
		}

		private static Vector3f place(ModelPart.Polygon polygon, int i) {
			ModelPart.Vertex vertex = polygon.vertices()[i];
			return new Vector3f(vertex.x(), vertex.y(), vertex.z());
		}
	}

	/** How many sides were left out so far. Only the test reads it. */
	public static int skipped;
	private static final Vector3f NORMAL = new Vector3f();
	/** For each way a side can look, how it catches the light. */
	private static final int[] LIGHT = new int[6];
	/** For each corner of a box, its place on the screen and its color. */
	private static final long[] XY = new long[8], Z_COLOR = new long[8];

	private MobBoxes() {}

	/** Draws the boxes of one body part. False if the game has to do it. */
	public static boolean draw(List<ModelPart.Cube> boxes, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
		if (!ON || !Modules.FAST_DRAWING.on() || !RenderSystem.isOnRenderThread()) return false;
		TextureAtlasSprite sprite = null; // Chests have their picture in a big one with many others.
		if (out.getClass() == SpriteCoordinateExpander.class) {
			sprite = ((SpriteCoordinateExpanderAccessor) out).pneumono$sprite();
			out = ((SpriteCoordinateExpanderAccessor) out).pneumono$delegate();
		}
		if (!(out instanceof Room room) || !room.pneumono$forMobs()) return false;
		for (int i = 0, size = boxes.size(); i < size; i++) if (!shape(boxes, i).known) return false;

		Matrix4f m = pose.pose();
		Unseen unseen = room.pneumono$unseen();
		boolean look = unseen != null && unseen != Unseen.NOTHING && BackFaces.start(m) && (unseen.dropped ? !BackFaces.mirrored : color >>> 24 == 255);
		for (int axis = 0; axis < 3; axis++) {
			Vector3f normal = pose.normal().getColumn(axis, NORMAL).normalize();
			LIGHT[axis * 2] = light(-normal.x, -normal.y, -normal.z);
			LIGHT[axis * 2 + 1] = light(normal.x, normal.y, normal.z);
		}
		long tint = Integer.toUnsignedLong(ARGB.toABGR(color)) << 32, rest = Integer.toUnsignedLong(overlay) | (long) light << 32;
		for (int i = 0, size = boxes.size(); i < size; i++) {
			Shape shape = shape(boxes, i);
			int hidden = look && !shape.thin ? hidden(shape, unseen) : 0, sides = shape.side.length, left = 0;
			for (int s = 0; s < sides; s++) left += hidden >> shape.side[s] & 1;
			skipped += left;
			if (left == sides) continue;
			long to = room.pneumono$room((sides - left) * 4);
			corners(shape, m, tint);
			for (int s = 0; s < sides; s++) {
				if ((hidden >> shape.side[s] & 1) != 0) continue;
				int normal = LIGHT[shape.side[s]];
				for (int j = s * 4, end = j + 4; j < end; j++, to += CORNER) {
					int corner = shape.corner[j];
					long spot = shape.spot[j];
					if (sprite != null) spot = two(sprite.getU(first(spot)), sprite.getV(second(spot)));
					MemoryUtil.memPutLong(to, XY[corner]);
					MemoryUtil.memPutLong(to + 8, Z_COLOR[corner]);
					MemoryUtil.memPutLong(to + 16, spot);
					MemoryUtil.memPutLong(to + 24, rest);
					MemoryUtil.memPutInt(to + 32, normal);
				}
			}
		}
		return true;
	}

	/** The sides that you can't see, one bit for each way they look. */
	private static int hidden(Shape shape, Unseen unseen) {
		float x = BackFaces.EYE.x, y = BackFaces.EYE.y, z = BackFaces.EYE.z, slack = BackFaces.slack;
		int away = (x > shape.x0 + slack ? 1 : 0) | (x < shape.x1 - slack ? 2 : 0) | (y > shape.y0 + slack ? 4 : 0) | (y < shape.y1 - slack ? 8 : 0)
				| (z > shape.z0 + slack ? 16 : 0) | (z < shape.z1 - slack ? 32 : 0);
		if (unseen.dropped) return away;
		int sides = unseen.picture.sides(shape), solid = sides & 63, empty = sides >> 6;
		// The far sides are covered if all the others are solid. Very close by, your view starts inside the box.
		float near = 3 * slack;
		boolean outside = x < shape.x0 - near || x > shape.x1 + near || y < shape.y0 - near || y > shape.y1 + near || z < shape.z0 - near || z > shape.z1 + near;
		return outside && (~away & 63 & ~solid) == 0 ? away | empty : empty;
	}

	/** Works out where the corners are, in the same order as the game does. Another one could change the last digit. */
	private static void corners(Shape shape, Matrix4f m, long tint) {
		for (int i = 0; i < 4; i++) {
			float y = (i & 1) == 0 ? shape.y0 : shape.y1, z = (i & 2) == 0 ? shape.z0 : shape.z1;
			float px = m.m10() * y + (m.m20() * z + m.m30()), py = m.m11() * y + (m.m21() * z + m.m31()), pz = m.m12() * y + (m.m22() * z + m.m32());
			XY[i * 2] = two(m.m00() * shape.x0 + px, m.m01() * shape.x0 + py);
			XY[i * 2 + 1] = two(m.m00() * shape.x1 + px, m.m01() * shape.x1 + py);
			Z_COLOR[i * 2] = Integer.toUnsignedLong(Float.floatToRawIntBits(m.m02() * shape.x0 + pz)) | tint;
			Z_COLOR[i * 2 + 1] = Integer.toUnsignedLong(Float.floatToRawIntBits(m.m02() * shape.x1 + pz)) | tint;
		}
	}

	private static Shape shape(List<ModelPart.Cube> boxes, int i) {
		return ((Box) boxes.get(i)).pneumono$shape();
	}

	private static int light(float x, float y, float z) {
		return (int) (x * 127) & 255 | ((int) (y * 127) & 255) << 8 | ((int) (z * 127) & 255) << 16;
	}

	private static long two(float first, float second) {
		return Integer.toUnsignedLong(Float.floatToRawIntBits(first)) | (long) Float.floatToRawIntBits(second) << 32;
	}

	static float first(long two) {
		return Float.intBitsToFloat((int) two);
	}

	static float second(long two) {
		return Float.intBitsToFloat((int) (two >>> 32));
	}
}
