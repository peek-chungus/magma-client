package small;

import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.IntSupplier;

/**
 * Jobs that the processor has in Minecraft, written the same way in Java and in Rust. Everything they work on is made up from numbers, or is the
 * saved land, so that both get exactly the same work and have to come to the same result.
 */
final class Jobs {
	/** How many directions the search is measured for. */
	private static final int DIRECTIONS = 36;

	private static final int MOBS = 200, PARTS = 6, CORNERS = 24;
	/** The size of one corner of a mob, in bytes. */
	private static final int CORNER = 36;

	/** A section and the blocks around it. */
	private static final int EDGE = 18, BLOCKS = EDGE * EDGE * EDGE, PIECES = 16;
	/** The size of one corner of the land, in bytes. */
	private static final int LAND_CORNER = 16;

	/** One chunk is worked out at 5 x 5 places with 49 heights each, and what is between them follows from those. */
	private static final int WIDE = 5, HIGH = 49, POINTS = WIDE * WIDE * HIGH, OCTAVES = 8;

	private final Files.Land land;
	private final Search search;
	private final double[] eyes;
	private final float[][] views = new float[DIRECTIONS][];
	private final Draws.Batches batches = new Draws.Batches();
	private final float[] sines = new float[65536];
	private final Model model = new Model();
	private final float[] mobs = new float[MOBS * 5];
	private final Piece[] pieces = new Piece[PIECES];
	private final Around[] around = around();
	private final Noise[] noises = new Noise[OCTAVES];

	private Jobs(Path folder, String size) throws IOException {
		land = new Files.Land(folder);
		Files.View view = Files.Views.read(folder, size).views()[0];
		eyes = view.eyes();
		search = new Search(land);
		for (int i = 0; i < DIRECTIONS; i++) views[i] = Camera.times(view.projection(), Camera.rotation(i * 360f / DIRECTIONS, view.pitch()));
		for (int i = 0; i < sines.length; i++) sines[i] = (float) sine(i * Math.PI / 32768);
		Random random = new Random();
		for (int i = 0; i < mobs.length; i += 5) {
			mobs[i] = random.part() * 32;
			mobs[i + 1] = random.part() * 4;
			mobs[i + 2] = random.part() * 32;
			mobs[i + 3] = random.part() * 6;
			mobs[i + 4] = random.part() * 6;
		}
		for (int i = 0; i < PIECES; i++) pieces[i] = new Piece((i & 3) * 16, 48 + (i >> 2 & 1) * 16, (i >> 3) * 16);
		for (int i = 0; i < OCTAVES; i++) noises[i] = new Noise(random);
	}

	/** Room for the result of every job, in bytes. */
	private long room() {
		return Math.max(Math.max((long) land.areas.length * land.layers.length * Files.SECTIONS * Files.SIDES * Draws.COMMAND * 4, (long) MOBS * PARTS * CORNERS * CORNER),
				Math.max((long) PIECES * 4096 * 6 * 4 * LAND_CORNER, (long) POINTS * 8));
	}

	/** Finds what is in view. Gives back how many sections that are. */
	private int search(int direction) {
		search.run(views[direction], eyes);
		int found = 0;
		for (int i = 0; i < search.areaCount; i++) found += search.counts[search.areas[i]];
		return found;
	}

	/** Lists what the card has to draw for the last search. Gives back how many commands that are. */
	private int list(long out) {
		int count = 0;
		for (int layer = 0; layer < land.layers.length; layer++) count = Draws.write(land, layer, search, eyes, 1, out, count, batches);
		return count;
	}

	/** Moves the arms, legs and heads of 200 mobs, and writes down all corners the way the game has them. Gives back how many corners. */
	private int mobs(long out) {
		long to = out;
		float[] corners = model.corners;
		for (int mob = 0; mob < mobs.length; mob += 5) {
			float x = mobs[mob], y = mobs[mob + 1], z = mobs[mob + 2], yaw = mobs[mob + 3], walk = mobs[mob + 4];
			float sin = sin(yaw), cos = cos(yaw), swing = cos(walk) * 0.8f;
			for (int part = 0; part < PARTS; part++) {
				float pivotX = Model.PIVOTS[part * 3], pivotY = Model.PIVOTS[part * 3 + 1], pivotZ = Model.PIVOTS[part * 3 + 2];
				float pitch = Model.SWINGS[part] * swing, roll = Model.SWINGS[part] * 0.1f;
				float sinX = sin(pitch), cosX = cos(pitch), sinZ = sin(roll), cosZ = cos(roll);
				// The part turns around its own middle first, and then together with the mob.
				float a0 = cosZ, a1 = -sinZ, a2 = 0, a3 = cosX * sinZ, a4 = cosX * cosZ, a5 = -sinX, a6 = sinX * sinZ, a7 = sinX * cosZ, a8 = cosX;
				float t0 = cos * a0 + sin * a6, t1 = cos * a1 + sin * a7, t2 = cos * a2 + sin * a8;
				float t6 = cos * a6 - sin * a0, t7 = cos * a7 - sin * a1, t8 = cos * a8 - sin * a2;
				float moveX = x + cos * pivotX + sin * pivotZ, moveY = y + pivotY, moveZ = z + cos * pivotZ - sin * pivotX;
				for (int face = 0; face < 6; face++) {
					float faceX = Model.NORMALS[face * 3], faceY = Model.NORMALS[face * 3 + 1], faceZ = Model.NORMALS[face * 3 + 2];
					float normalX = t0 * faceX + t1 * faceY + t2 * faceZ;
					float normalY = a3 * faceX + a4 * faceY + a5 * faceZ;
					float normalZ = t6 * faceX + t7 * faceY + t8 * faceZ;
					int packed = pack(normalX) | pack(normalY) << 8 | pack(normalZ) << 16;
					int from = (part * 6 + face) * 4 * 5;
					for (int corner = from; corner < from + 4 * 5; corner += 5) {
						float px = corners[corner], py = corners[corner + 1], pz = corners[corner + 2];
						MemoryUtil.memPutFloat(to, t0 * px + t1 * py + t2 * pz + moveX);
						MemoryUtil.memPutFloat(to + 4, a3 * px + a4 * py + a5 * pz + moveY);
						MemoryUtil.memPutFloat(to + 8, t6 * px + t7 * py + t8 * pz + moveZ);
						MemoryUtil.memPutInt(to + 12, -1);
						MemoryUtil.memPutFloat(to + 16, corners[corner + 3]);
						MemoryUtil.memPutFloat(to + 20, corners[corner + 4]);
						MemoryUtil.memPutInt(to + 24, 10 << 16);
						MemoryUtil.memPutInt(to + 28, 240 << 16 | 240);
						MemoryUtil.memPutInt(to + 32, packed);
						to += CORNER;
					}
				}
			}
		}
		return (int) (to - out) / CORNER;
	}

	private float sin(float angle) {
		return sines[(int) (angle * 10430.378f) & 65535];
	}

	private float cos(float angle) {
		return sines[(int) (angle * 10430.378f + 16384) & 65535];
	}

	/** Whole numbers in a byte, as the game packs directions. */
	private static int pack(float value) {
		return (int) (Math.max(-1, Math.min(1, value)) * 127) & 255;
	}

	private static final int[] FRONT = {-1, 1, -EDGE * EDGE, EDGE * EDGE, -EDGE, EDGE};
	private static final float[] SHADES = {0.6f, 0.6f, 0.5f, 1, 0.8f, 0.8f}, DARK = {1, 0.8f, 0.6f, 0.4f};

	/** Turns 16 sections of blocks into faces, with smooth shadows in the corners. Gives back how many corners. */
	private int faces(long out) {
		long to = out;
		for (Piece piece : pieces) {
			byte[] blocks = piece.blocks, lights = piece.light;
			for (int y = 1; y < 17; y++) {
				for (int z = 1; z < 17; z++) {
					for (int x = 1; x < 17; x++) {
						int at = (y * EDGE + z) * EDGE + x, block = blocks[at];
						if (block == 0) continue;
						for (int side = 0; side < 6; side++) {
							int front = at + FRONT[side];
							if (blocks[front] != 0) continue;
							int texture = (block * 6 + side) * 16;
							for (int corner = 0; corner < 4; corner++) {
								Around about = around[side * 4 + corner];
								int one = at + about.one, two = at + about.two, both = at + about.both;
								boolean oneFull = blocks[one] != 0, twoFull = blocks[two] != 0;
								// Behind two full blocks nobody can see the third.
								boolean bothFull = oneFull && twoFull || blocks[both] != 0;
								int own = lights[front];
								int light = own + (oneFull ? own : lights[one]) + (twoFull ? own : lights[two]) + (bothFull ? own : lights[both]);
								float shade = SHADES[side] * DARK[(oneFull ? 1 : 0) + (twoFull ? 1 : 0) + (bothFull ? 1 : 0)];
								int gray = (int) (shade * 255);
								MemoryUtil.memPutInt(to, (x + about.x) * 2048 & 0xFFFF | ((y + about.y) * 2048 & 0xFFFF) << 16);
								MemoryUtil.memPutInt(to + 4, (z + about.z) * 2048 & 0xFFFF | light << 18);
								MemoryUtil.memPutInt(to + 8, (texture & 1023) * 32 + (corner & 1) * 511 | ((texture >> 10) * 32 + (corner >> 1) * 511) << 16);
								MemoryUtil.memPutInt(to + 12, gray | gray << 8 | gray << 16 | 255 << 24);
								to += LAND_CORNER;
							}
						}
					}
				}
			}
		}
		return (int) (to - out) / LAND_CORNER;
	}

	/** Works out where one new chunk has stone and where it has air. Gives back how many places. */
	private int noise(long out) {
		int count = 0;
		for (int x = 0; x < WIDE; x++) {
			for (int z = 0; z < WIDE; z++) {
				for (int y = 0; y < HIGH; y++) {
					double sum = 0, scale = 1.0 / 128, weight = 1;
					for (Noise noise : noises) {
						sum += noise.at(x * 4.0 * scale, y * 8.0 * scale, z * 4.0 * scale) * weight;
						scale *= 2;
						weight *= 0.5;
					}
					MemoryUtil.memPutDouble(out + count * 8L, sum);
					count++;
				}
			}
		}
		return count;
	}

	/** Random numbers that are the same in every language. */
	private static final class Random {
		private int state = 1;

		int next() {
			state ^= state << 13;
			state ^= state >>> 17;
			state ^= state << 5;
			return state;
		}

		/** From 0 to just below 1. */
		float part() {
			return (next() >>> 8) / 16777216f;
		}
	}

	/** The language's own sine can differ in the last digit. This one only adds and multiplies. */
	private static double sine(double angle) {
		double turned = angle > Math.PI * 1.5 ? angle - Math.PI * 2 : angle > Math.PI * 0.5 ? Math.PI - angle : angle;
		double square = turned * turned, sum = turned, term = turned;
		for (int i = 1; i < 12; i++) {
			term *= -square / (2 * i * (2 * i + 1));
			sum += term;
		}
		return sum;
	}

	/** Something with a head, a body, two arms and two legs. */
	private static final class Model {
		/** West, east, down, up, north, south. */
		static final float[] NORMALS = {-1, 0, 0, 1, 0, 0, 0, -1, 0, 0, 1, 0, 0, 0, -1, 0, 0, 1};
		static final float[] PIVOTS = {0, 1.5f, 0, 0, 1.125f, 0, -0.375f, 1.125f, 0, 0.375f, 1.125f, 0, -0.125f, 0.375f, 0, 0.125f, 0.375f, 0};
		/** How far and in which direction each part swings while walking. */
		static final float[] SWINGS = {0.1f, 0, 1, -1, -1.4f, 1.4f};
		private static final float[] SIZES = {4, 8, 4, 4, 12, 2, 2, 12, 2, 2, 12, 2, 2, 12, 2, 2, 12, 2};

		/** For each part and face four corners: the place, and the place on the texture. */
		final float[] corners = new float[PARTS * CORNERS * 5];

		Model() {
			int to = 0;
			for (int part = 0; part < PARTS; part++) {
				for (int face = 0; face < 6; face++) {
					int axis = face >> 1;
					for (int corner = 0; corner < 4; corner++, to += 5) {
						float right = corner == 1 || corner == 2 ? 1 : 0, up = corner >> 1;
						int first = (axis + 1) % 3, second = (axis + 2) % 3;
						corners[to + axis] = NORMALS[face * 3 + axis] * SIZES[part * 3 + axis] / 16;
						corners[to + first] = (right * 2 - 1) * SIZES[part * 3 + first] / 16;
						corners[to + second] = (up * 2 - 1) * SIZES[part * 3 + second] / 16;
						corners[to + 3] = right * 0.125f;
						corners[to + 4] = up * 0.25f;
					}
				}
			}
		}
	}

	/** The blocks that throw their shadow on one corner of a face, and where the corner is. */
	private record Around(int one, int two, int both, int x, int y, int z) {}

	private static Around[] around() {
		int[] step = {1, EDGE * EDGE, EDGE};
		Around[] around = new Around[6 * 4];
		for (int side = 0; side < 6; side++) {
			int axis = side >> 1, front = side & 1, first = (axis + 1) % 3, second = (axis + 2) % 3;
			for (int corner = 0; corner < 4; corner++) {
				int right = corner == 1 || corner == 2 ? 1 : 0, up = corner >> 1;
				int out = step[axis] * (front * 2 - 1), one = step[first] * (right * 2 - 1), two = step[second] * (up * 2 - 1);
				int[] place = new int[3];
				place[axis] = front;
				place[first] = right;
				place[second] = up;
				around[side * 4 + corner] = new Around(out + one, out + two, out + one + two, place[0], place[1], place[2]);
			}
		}
		return around;
	}

	private static final class Piece {
		/** 0 is air. Along x first, then z, then y. */
		final byte[] blocks = new byte[BLOCKS], light = new byte[BLOCKS];

		/** Hills with grass, dirt, stone and caves. */
		Piece(int fromX, int fromY, int fromZ) {
			int at = 0;
			for (int y = fromY - 1; y < fromY + 17; y++) {
				for (int z = fromZ - 1; z < fromZ + 17; z++) {
					for (int x = fromX - 1; x < fromX + 17; x++) {
						int top = 56 + (smooth(x, 0, z) * 24 >> 8);
						boolean cave = smooth(x, y + 1000, z) > 150;
						blocks[at] = (byte) (y > top || cave ? 0 : y == top ? 1 : y > top - 4 ? 2 : 3);
						light[at] = (byte) (15 - Math.max(0, Math.min(12, top - y)));
						at++;
					}
				}
			}
		}

		/** A random number from 0 to 255 for each place, which changes little by little. */
		private static int smooth(int x, int y, int z) {
			int cellX = x >> 3, cellY = y >> 3, cellZ = z >> 3, sum = 0;
			x &= 7;
			y &= 7;
			z &= 7;
			for (int i = 0; i < 8; i++) {
				int right = i & 1, up = i >> 1 & 1, back = i >> 2;
				int weight = (right == 1 ? x : 8 - x) * (up == 1 ? y : 8 - y) * (back == 1 ? z : 8 - z);
				int number = (cellX + right) * 374761393 + (cellY + up) * 668265263 + (cellZ + back) * 1274126177;
				number = (number ^ number >>> 13) * 1274126177;
				sum += (number >>> 16 & 255) * weight;
			}
			return sum >> 9;
		}
	}

	/** Ken Perlin's noise. The game makes its land from many of these. */
	private static final class Noise {
		/** The twelve ways to the edges of a cube, four of them twice. */
		private static final int[] SLOPES = {1, 1, 0, -1, 1, 0, 1, -1, 0, -1, -1, 0, 1, 0, 1, -1, 0, 1, 1, 0, -1, -1, 0, -1, 0, 1, 1, 0, -1, 1, 0, 1, -1, 0, -1, -1, 1, 1, 0, 0, -1, 1, -1, 1, 0, 0, -1, -1};

		/** All numbers from 0 to 255 in a random order, twice. */
		private final int[] order = new int[512];
		/** A direction for each number. */
		private final double[] slopesX = new double[256], slopesY = new double[256], slopesZ = new double[256];

		Noise(Random random) {
			for (int i = 0; i < 256; i++) order[i] = i;
			for (int i = 0; i < 256; i++) {
				int other = i + Integer.remainderUnsigned(random.next(), 256 - i), number = order[i];
				order[i] = order[other];
				order[other] = number;
			}
			System.arraycopy(order, 0, order, 256, 256);
			for (int i = 0; i < 256; i++) {
				slopesX[i] = SLOPES[(i & 15) * 3];
				slopesY[i] = SLOPES[(i & 15) * 3 + 1];
				slopesZ[i] = SLOPES[(i & 15) * 3 + 2];
			}
		}

		private int order(int i) {
			return order[i & 511];
		}

		private double slope(int number, double x, double y, double z) {
			number &= 255;
			return slopesX[number] * x + slopesY[number] * y + slopesZ[number] * z;
		}

		double at(double x, double y, double z) {
			double cellX = Math.floor(x), cellY = Math.floor(y), cellZ = Math.floor(z);
			x -= cellX;
			y -= cellY;
			z -= cellZ;
			int i = (int) cellX & 255, j = (int) cellY & 255, k = (int) cellZ & 255;
			int left = order(i), right = order(i + 1);
			int a = order(left + j), b = order(left + j + 1), c = order(right + j), d = order(right + j + 1);
			double across = ease(x), up = ease(y), back = ease(z);
			return mix(back,
					mix(up,
							mix(across, slope(order(a + k), x, y, z), slope(order(c + k), x - 1, y, z)),
							mix(across, slope(order(b + k), x, y - 1, z), slope(order(d + k), x - 1, y - 1, z))),
					mix(up,
							mix(across, slope(order(a + k + 1), x, y, z - 1), slope(order(c + k + 1), x - 1, y, z - 1)),
							mix(across, slope(order(b + k + 1), x, y - 1, z - 1), slope(order(d + k + 1), x - 1, y - 1, z - 1))));
		}

		private static double ease(double part) {
			return part * part * part * (part * (part * 6 - 15) + 10);
		}

		private static double mix(double part, double a, double b) {
			return a + part * (b - a);
		}
	}

	/** The same jobs, done by Rust for Java. Only numbers and places in memory go back and forth, so nothing gets copied. */
	private static final class Rust {
		/** Does nothing, to see what a call costs. */
		static native int nothing(int number);

		/** The text is the folder of the land, a zero, and the size of the window. */
		static native long open(long text, int length);

		static native int search(long jobs, int direction);

		static native int list(long jobs, long out);

		static native int mobs(long jobs, long out);

		static native int faces(long jobs, long out);

		static native int noise(long jobs, long out);

		/** The same as {@code noise}, but the processor works on four heights at once. Java has no finished way to ask for that. */
		static native int noiseWide(long jobs, long out);
	}

	private static long result;

	/** Measures one job. It gives back how much of {@code out} it filled, in things of {@code size} bytes, or its result if that is 0. */
	private static String measure(String name, int times, long out, int size, IntSupplier job) {
		long began = System.nanoTime();
		int count = job.getAsInt();
		double first = (System.nanoTime() - began) / 1e3 / times, micros = Clock.measure(job) / 1e3 / times;
		int result = count;
		if (size > 0) {
			result = 0;
			for (long at = 0; at < (long) count * size; at += 4) result = result * 31 + MemoryUtil.memGetInt(out + at);
		}
		return String.format(Locale.ROOT, "\"%s\": {\"micros\": %.4f, \"firstMicros\": %.4f, \"result\": %d}", name, micros, first, result);
	}

	/** Measures all jobs, first in Java and then with the Rust library. */
	static String run(Path folder, String size, Path library) throws IOException {
		Jobs jobs = new Jobs(folder, size);
		long out = MemoryUtil.nmemCallocChecked(1, jobs.room());
		String java = String.join(",\n\t\t",
				measure("search", DIRECTIONS, out, 0, () -> {
					int found = 0;
					for (int direction = 0; direction < DIRECTIONS; direction++) found += jobs.search(direction);
					return found;
				}),
				measure("list", 1, out, 0, () -> jobs.list(out)),
				measure("mobs", 1, out, CORNER, () -> jobs.mobs(out)),
				measure("faces", 1, out, LAND_CORNER, () -> jobs.faces(out)),
				measure("noise", 1, out, 8, () -> jobs.noise(out)));
		String rust = "";
		if (library != null) {
			System.load(library.toAbsolutePath().toString());
			byte[] text = (folder.toAbsolutePath() + "\0" + size).getBytes(StandardCharsets.UTF_8);
			long place = MemoryUtil.nmemAllocChecked(text.length);
			for (int i = 0; i < text.length; i++) MemoryUtil.memPutByte(place + i, text[i]);
			long there = Rust.open(place, text.length);
			rust = String.join(",\n\t\t",
					measure("nothing", 1000, out, 0, () -> {
						int sum = 0;
						for (int i = 0; i < 1000; i++) sum += Rust.nothing(i);
						return sum;
					}),
					measure("search", DIRECTIONS, out, 0, () -> {
						int found = 0;
						for (int direction = 0; direction < DIRECTIONS; direction++) found += Rust.search(there, direction);
						return found;
					}),
					measure("list", 1, out, 0, () -> Rust.list(there, out)),
					measure("mobs", 1, out, CORNER, () -> Rust.mobs(there, out)),
					measure("faces", 1, out, LAND_CORNER, () -> Rust.faces(there, out)),
					measure("noise", 1, out, 8, () -> Rust.noise(there, out)),
					measure("noiseWide", 1, out, 8, () -> Rust.noiseWide(there, out)));
		}
		return "{\n\t\"program\": \"Java\",\n\t\"jobs\": {\n\t\t" + java + "\n\t},\n\t\"rustFromJava\": {\n\t\t" + rust + "\n\t}\n}\n";
	}

	/** How long something takes. */
	private static final class Clock {
		/** How long to get warm, and how long each try is at least, in nanoseconds. */
		private static final long WARM_UP = 1_000_000_000, TRY = 10_000_000;
		private static final int TRIES = 31;

		/** In nanoseconds, the middle of all tries. */
		static double measure(IntSupplier job) {
			long spent = 0;
			int times = 1;
			while (spent < WARM_UP) {
				long time = time(job, times);
				if (time < TRY) times *= 2;
				spent += time;
			}
			double[] tries = new double[TRIES];
			for (int i = 0; i < TRIES; i++) tries[i] = (double) time(job, times) / times;
			Arrays.sort(tries);
			return tries[TRIES / 2];
		}

		private static long time(IntSupplier job, int times) {
			long began = System.nanoTime();
			for (int i = 0; i < times; i++) result += job.getAsInt();
			return System.nanoTime() - began;
		}
	}
}
