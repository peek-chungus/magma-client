package dev.pneumono.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.util.Arrays;

/**
 * Mobs, chests and items are made of faces that never change. Only the way a body part or an item is turned does. Normally the processor
 * works out all corners of all faces from that, and sends them to the graphics card in every frame. With this, the card keeps the faces,
 * and only hears how each part is turned and which of its faces are in view, which is about an eighth as much. A small program on the
 * card, corners.comp, does the rest. {@link Mesh#write} does the same here, for anyone else who wants to see the corners.
 * Both take the same steps in the same order, so every bit is the same. Render thread only.
 */
public final class CardCorners {
	/** Who has room for corners that the card works out. */
	public interface Holder {
		/** Writes them there after all, because the card won't do it. */
		void pneumono$write();
	}

	/** Bytes for each face, for each part and for up to eight faces of a part. The program on the card has the same numbers. */
	public static final int FACE = 84, PART = 104, SHOWN = 16;
	/** In place of a side: the face looks some other way, which comes with it in every frame. */
	public static final int TURNED = 255;
	/** Kinds of parts: with a picture that is part of a big one, and with the sides of a block. */
	public static final int SPRITE = 1, BLOCK = 2;
	private static final int MOST_FACES = 1 << 18, MOST_PARTS = 1 << 20, MOST_SHOWN = 500_000, MOST_MESHES = 1 << 12;

	/** Whether the card does it in this frame. */
	public static boolean on;
	/** How many faces of mobs and items there were in this frame, whoever worked them out. */
	public static int seen;
	private static final Memory FACES = new Memory(FACE), PARTS = new Memory(PART), ALL_SHOWN = new Memory(SHOWN);
	private static Mesh[] meshes = new Mesh[64];
	private static int count;
	/** Goes up when all faces are forgotten. */
	private static int age;
	private static boolean full;

	private CardCorners() {}

	/** A list that grows. */
	public static final class Memory {
		private final int size;
		private long address;
		private int count, room;

		private Memory(int size) {
			this.size = size;
		}

		private long add(int more) {
			if (count + more > room) {
				room = Math.max(count + more, Math.max(1024, room * 2));
				address = MemoryUtil.nmemReallocChecked(address, (long) room * size);
			}
			count += more;
			return at(count - more);
		}

		public long at(int i) {
			return address + (long) i * size;
		}

		public int count() {
			return count;
		}

		/** How many there can be before it has to grow. */
		public int room() {
			return room;
		}
	}

	/** Faces that are drawn together. */
	public static final class Mesh {
		private final int number;
		/** Null as soon as nobody needs the corners there any more. */
		private Holder holder;
		/** Bytes for each corner. */
		private int size;
		private int start, end, faces;
		/** Where the card puts the corners, or -1 if it has nothing to do. */
		private long to;
		/** The last faces that were added one by one: their part, the first one, and how far behind that the last one is. */
		private int part, first, last;

		private Mesh(int number) {
			this.number = number;
		}

		public int faces() {
			return faces;
		}

		public int size() {
			return size;
		}

		public long to() {
			return to;
		}

		public void to(long to) {
			this.to = to;
		}

		public void holder(Holder holder) {
			this.holder = holder;
		}

		/** Adds up to eight faces that follow each other, with one bit for each one that is in view. */
		public void add(int face, int shown, int part, int look) {
			long at = ALL_SHOWN.add(1);
			MemoryUtil.memPutLong(at, Corners.two(face | shown << 24, part | number << 20));
			MemoryUtil.memPutLong(at + 8, Corners.two(faces, look));
			faces += Integer.bitCount(shown);
			end = ALL_SHOWN.count;
			this.part = -1;
		}

		/** Adds one face. {@code look} is for one that looks some other way than to the six sides, otherwise 0. */
		public void add(int face, int part, int look) {
			int step = face - first;
			if (part == this.part && look == 0 && step > last && step < 8 && end == ALL_SHOWN.count) {
				long at = ALL_SHOWN.at(end - 1);
				MemoryUtil.memPutInt(at, MemoryUtil.memGetInt(at) | 1 << 24 + step);
				faces++;
				last = step;
				return;
			}
			add(face, 1, part, look);
			if (look != 0) return;
			this.part = part;
			first = face;
			last = 0;
		}

		/** Adds everything that was added between these two moments once more, see {@link #shown}. */
		public void again(int from, int to) {
			for (int i = from; i < to; i++) {
				long at = ALL_SHOWN.at(i);
				int what = MemoryUtil.memGetInt(at);
				add(what & 0xffffff, what >>> 24, MemoryUtil.memGetInt(at + 4) & 0xfffff, MemoryUtil.memGetInt(at + 12));
			}
		}

		/** Does what the card would do. */
		public void write(long to) {
			for (int i = start; i < end; i++) {
				long at = ALL_SHOWN.at(i);
				int part = MemoryUtil.memGetInt(at + 4);
				if (part >>> 20 != number) continue;
				int shown = MemoryUtil.memGetInt(at) >>> 24, look = MemoryUtil.memGetInt(at + 12);
				long face = FACES.at(MemoryUtil.memGetInt(at) & 0xffffff), next = to + 4L * size * MemoryUtil.memGetInt(at + 8);
				for (; shown != 0; shown >>= 1, face += FACE) {
					if ((shown & 1) == 0) continue;
					CardCorners.write(face, PARTS.at(part & 0xfffff), look, next, size);
					next += 4L * size;
				}
			}
		}
	}

	/** Called before anything is drawn in a new frame. The card has all it needs for the last one. */
	public static void newFrame(boolean on) {
		for (int i = 0; i < count; i++) if (meshes[i].holder != null) meshes[i].holder.pneumono$write();
		count = PARTS.count = ALL_SHOWN.count = seen = 0;
		if (full) {
			full = false;
			FACES.count = 0;
			age++;
		}
		CardCorners.on = on;
	}

	/** A new mesh with that many bytes for each corner, or null if there are too many in this frame. */
	public static Mesh mesh(Holder holder, int size) {
		if (count == MOST_MESHES) return null;
		if (count == meshes.length) meshes = Arrays.copyOf(meshes, count * 2);
		Mesh mesh = meshes[count];
		if (mesh == null) mesh = meshes[count] = new Mesh(count);
		count++;
		mesh.holder = holder;
		mesh.size = size;
		mesh.start = mesh.end = ALL_SHOWN.count;
		mesh.faces = 0;
		mesh.to = mesh.part = -1;
		return mesh;
	}

	/** Whether that many faces can still be added, each with a part of its own if it has to be. */
	public static boolean room(int faces) {
		return ALL_SHOWN.count + faces <= MOST_SHOWN && PARTS.count + faces <= MOST_PARTS;
	}

	public static int meshes() {
		return count;
	}

	public static Mesh mesh(int i) {
		return meshes[i];
	}

	/** Which faces are in view, up to eight each. */
	public static Memory shown() {
		return ALL_SHOWN;
	}

	public static Memory parts() {
		return PARTS;
	}

	/** Everything that the card has to keep. */
	public static Memory faces() {
		return FACES;
	}

	/** If this is not what it was, the numbers of all faces are old. */
	public static int age() {
		return age;
	}

	/** Numbers for new faces that follow each other. Returns the first one, or -1 if there is no room left in this frame. */
	public static int faces(int more) {
		if (full || FACES.count + more > MOST_FACES) {
			full = true;
			return -1;
		}
		FACES.add(more);
		return FACES.count - more;
	}

	/** Says where a corner of a new face is, and where in the picture. */
	public static void corner(int face, int corner, float x, float y, float z, long spot) {
		long at = FACES.at(face) + corner * 20L;
		MemoryUtil.memPutLong(at, Corners.two(x, y));
		MemoryUtil.memPutFloat(at + 8, z);
		MemoryUtil.memPutLong(at + 12, spot);
	}

	/** Says which side a new face looks to, as an item and as part of a block, and how much it glows by itself. */
	public static void look(int face, int side, int blockSide, int glow) {
		MemoryUtil.memPutInt(FACES.at(face) + 80, side & 255 | (blockSide & 255) << 8 | glow << 16);
	}

	/** Adds something that is turned as a whole, and returns its number. {@code looks} is how each of the six sides catches the light. */
	public static int part(Matrix4f m, int[] looks, int color, int overlay, int light, int kind) {
		long to = PARTS.add(1);
		MemoryUtil.memPutLong(to, Corners.two(m.m00(), m.m01()));
		MemoryUtil.memPutLong(to + 8, Corners.two(m.m02(), m.m10()));
		MemoryUtil.memPutLong(to + 16, Corners.two(m.m11(), m.m12()));
		MemoryUtil.memPutLong(to + 24, Corners.two(m.m20(), m.m21()));
		MemoryUtil.memPutLong(to + 32, Corners.two(m.m22(), m.m30()));
		MemoryUtil.memPutLong(to + 40, Corners.two(m.m31(), m.m32()));
		MemoryUtil.memPutLong(to + 48, Corners.two(looks[0], looks[1]));
		MemoryUtil.memPutLong(to + 56, Corners.two(looks[2], looks[3]));
		MemoryUtil.memPutLong(to + 64, Corners.two(looks[4], looks[5]));
		MemoryUtil.memPutLong(to + 72, Corners.two(color, overlay));
		MemoryUtil.memPutLong(to + 80, Corners.two(light, kind));
		return PARTS.count - 1;
	}

	/** Says where the picture of a part is in the big one. For {@link #SPRITE}. */
	public static void sprite(int part, TextureAtlasSprite sprite) {
		sprite(part, sprite.getU0(), sprite.getU1() - sprite.getU0(), sprite.getV0(), sprite.getV1() - sprite.getV0());
	}

	public static void sprite(int part, float u, float width, float v, float height) {
		long to = PARTS.at(part) + 88;
		MemoryUtil.memPutLong(to, Corners.two(u, width));
		MemoryUtil.memPutLong(to + 8, Corners.two(v, height));
	}

	/** One face, with the same steps as on the card. */
	private static void write(long face, long part, int look, long to, int size) {
		int sides = MemoryUtil.memGetInt(face + 80), glow = sides >>> 16, light = MemoryUtil.memGetInt(part + 80), kind = MemoryUtil.memGetInt(part + 84);
		int side = (kind & BLOCK) != 0 ? sides >> 8 & 255 : sides & 255;
		if (side != TURNED) look = MemoryUtil.memGetInt(part + 48 + side * 4L);
		if (glow != 0) light = glowing(light, glow);
		for (int i = 0; i < 4; i++, face += 20, to += size) {
			float x = MemoryUtil.memGetFloat(face), y = MemoryUtil.memGetFloat(face + 4), z = MemoryUtil.memGetFloat(face + 8);
			long spot = MemoryUtil.memGetLong(face + 12);
			if ((kind & SPRITE) != 0) spot = Corners.two(within(part + 88, (int) spot), within(part + 96, (int) (spot >>> 32)));
			for (int axis = 0; axis < 3; axis++) MemoryUtil.memPutFloat(to + axis * 4L, place(part + axis * 4L, x, y, z));
			if (size == Corners.GLINT) {
				MemoryUtil.memPutLong(to + 12, spot);
				continue;
			}
			MemoryUtil.memPutInt(to + 12, MemoryUtil.memGetInt(part + 72));
			MemoryUtil.memPutLong(to + 16, spot);
			MemoryUtil.memPutLong(to + 24, Corners.two(MemoryUtil.memGetInt(part + 76), light));
			MemoryUtil.memPutInt(to + 32, look);
		}
	}

	private static float place(long m, float x, float y, float z) {
		return MemoryUtil.memGetFloat(m) * x + (MemoryUtil.memGetFloat(m + 12) * y + (MemoryUtil.memGetFloat(m + 24) * z + MemoryUtil.memGetFloat(m + 36)));
	}

	private static float within(long sprite, int spot) {
		return MemoryUtil.memGetFloat(sprite) + MemoryUtil.memGetFloat(sprite + 4) * Float.intBitsToFloat(spot);
	}

	/** The light of a face that glows by itself: from other blocks in the lower half, and from the sky in the upper half. */
	static int glowing(int light, int glow) {
		return Math.max(light >> 4 & 15, glow) << 4 | Math.max(light >> 20 & 15, glow) << 20;
	}
}
