package small;

import java.util.Arrays;

/** Finds the sections that are in view. Starts where the player is and goes on through every side that can be seen through. */
final class Search {
	private static final int ALL_SIDES = 63;

	private final int width, height;
	private final int[] corner;
	/** Down, up, north, south, west, east. The opposite side is always the number with the last bit turned around. */
	private final int[] steps;

	// What is known about each section.
	private final int[] corners;
	private final long[] visibility;
	private final int[] area;
	private final short[] place;
	private final boolean[] filled;
	/** The sides that have another section behind them. */
	private final byte[] neighbors;

	// How the search got there. Only valid if it is the number of this search.
	private int number;
	private final int[] seen;
	private final byte[] came, ways, turns, far;
	private final int[] queue;

	// What it found.
	/** The areas, the nearest first. */
	final int[] areas;
	int areaCount;
	private final int[] areaSeen;
	/** For each area, how many of its sections are in view, and their places there. */
	final int[] counts;
	final short[] places;

	private final Planes planes = new Planes();

	Search(Files.Land land) {
		width = land.width;
		height = land.height;
		corner = land.corner;
		int sections = width * width * height, row = height, layer = width * height;
		steps = new int[] {-1, 1, -layer, layer, -row, row};
		corners = new int[sections * 3];
		neighbors = new byte[sections];
		int at = 0;
		for (int z = 0; z < width; z++) {
			for (int x = 0; x < width; x++) {
				for (int y = 0; y < height; y++) {
					corners[at * 3] = corner[0] + x * 16;
					corners[at * 3 + 1] = corner[1] + y * 16;
					corners[at * 3 + 2] = corner[2] + z * 16;
					boolean[] inside = {y > 0, y + 1 < height, z > 0, z + 1 < width, x > 0, x + 1 < width};
					for (int side = 0; side < inside.length; side++) if (inside[side]) neighbors[at] |= (byte) (1 << side);
					at++;
				}
			}
		}
		visibility = land.visibility;
		area = land.area;
		place = land.place;
		filled = land.filled;
		seen = new int[sections];
		came = new byte[sections];
		ways = new byte[sections];
		turns = new byte[sections];
		far = new byte[sections];
		queue = new int[sections];
		areas = new int[land.areas.length];
		areaSeen = new int[areas.length];
		counts = new int[areas.length];
		places = new short[areas.length * Files.SECTIONS];
	}

	/** The number of the section that the eyes are in. */
	int section(double[] eyes) {
		int x = (int) Math.floor(eyes[0]) - corner[0] >> 4, y = (int) Math.floor(eyes[1]) - corner[1] >> 4, z = (int) Math.floor(eyes[2]) - corner[2] >> 4;
		return (z * width + x) * height + y;
	}

	/** A view is a projection times a rotation. */
	void run(float[] view, double[] eyes) {
		planes.set(view, eyes);
		number++;
		areaCount = 0;
		int start = section(eyes), count = 0;
		seen[start] = number;
		came[start] = 0;
		ways[start] = ALL_SIDES;
		turns[start] = 0;
		far[start] = 0;
		queue[count++] = start;
		for (int next = 0; next < count; next++) {
			int at = queue[next];
			if (turns[at] > 1 || !planes.touch(corners[at * 3], corners[at * 3 + 1], corners[at * 3 + 2])) continue;
			boolean filled = this.filled[at];
			int area = this.area[at];
			if (area >= 0) {
				if (areaSeen[area] != number) {
					areaSeen[area] = number;
					counts[area] = 0;
					areas[areaCount++] = area;
				}
				if (filled) places[area * Files.SECTIONS + counts[area]++] = place[at];
			}
			int came = this.came[at], ways = this.ways[at], turns = this.turns[at], far = this.far[at] + 1;
			int out = (at == start ? ALL_SIDES : through(visibility[at], came)) & ways & neighbors[at];
			while (out != 0) {
				int side = Integer.numberOfTrailingZeros(out);
				out &= out - 1;
				int to = at + steps[side];
				if (seen[to] != number) {
					seen[to] = number;
					this.came[to] = 0;
					this.ways[to] = (byte) (ways & ~(1 << (side ^ 1)));
					this.turns[to] = (byte) (far < 10 ? 0 : 127);
					this.far[to] = (byte) far;
					queue[count++] = to;
				}
				this.came[to] |= (byte) (1 << side);
				// Whoever has to turn around too many corners to look at something can't see it.
				int turned = filled && (came & 1 << side) == 0 ? turns + 1 : turns;
				if (turned < this.turns[to]) this.turns[to] = (byte) turned;
			}
		}
	}

	/** The sides that can be seen from any of the sides that the search came in through. */
	private static int through(long visibility, int came) {
		int out = 0;
		for (int from = came; from != 0; from &= from - 1) out |= (int) (visibility >>> ((Integer.numberOfTrailingZeros(from) ^ 1) * 8));
		return out;
	}

	/** The six sides of the view. */
	private static final class Planes {
		private double x, y, z;
		/** For each side, four numbers a to d. A place is on the inner side if a * x + b * y + c * z + d >= 0. */
		private final float[] sides = new float[24];

		void set(float[] view, double[] eyes) {
			for (int side = 0; side < 6; side++) {
				float sign = (side & 1) == 0 ? 1 : -1;
				for (int i = 0; i < 4; i++) sides[side * 4 + i] = view[i * 4 + 3] + sign * view[i * 4 + (side >> 1)];
			}
			double[] at = Arrays.copyOf(eyes, 3), low = new double[3], high = new double[3];
			for (int i = 0; i < 3; i++) {
				low[i] = Math.floor(eyes[i] / 8) * 8;
				high[i] = Math.ceil(eyes[i] / 8) * 8;
			}
			// The client moves the view back until it has some of the 8 x 8 x 8 blocks around the eyes in it.
			while (!touchBox(at, low, high)) {
				for (int i = 0; i < 3; i++) at[i] -= view[i * 4 + 2] * 4;
			}
			x = at[0];
			y = at[1];
			z = at[2];
			// From here on, only for boxes with a size of 16: d is for the corner of the box that is the farthest inside.
			for (int side = 0; side < 24; side += 4) sides[side + 3] += (Math.max(sides[side], 0) + Math.max(sides[side + 1], 0) + Math.max(sides[side + 2], 0)) * 16;
		}

		private boolean touchBox(double[] at, double[] low, double[] high) {
			for (int side = 0; side < 24; side += 4) {
				float sum = sides[side + 3];
				for (int i = 0; i < 3; i++) sum += sides[side + i] * (float) ((sides[side + i] < 0 ? low[i] : high[i]) - at[i]);
				if (sum < 0) return false;
			}
			return true;
		}

		/** Whether any of a section is in view, or nearly. */
		boolean touch(int cornerX, int cornerY, int cornerZ) {
			float x = (float) (cornerX - this.x), y = (float) (cornerY - this.y), z = (float) (cornerZ - this.z);
			float[] sides = this.sides;
			for (int side = 0; side < 24; side += 4) {
				if (sides[side] * x + sides[side + 1] * y + sides[side + 2] * z + sides[side + 3] < 0) return false;
			}
			return true;
		}
	}
}
