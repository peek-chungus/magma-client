package small;

import org.lwjgl.system.MemoryUtil;

/** Writes the list of what the card has to draw. */
final class Draws {
	/** The size of a command in bytes. The card only reads the first 20. */
	static final int COMMAND = 32;
	/** The side of faces that don't look straight in one direction. They are always drawn. */
	private static final int ANY = 5;

	private Draws() {}

	/** What gets drawn with one call: some commands for one area. For each batch its area, the first command and how many. */
	static final class Batches {
		private int[] numbers = new int[64 * 3];
		int size;

		private void add(int area, int first, int count) {
			if (size * 3 == numbers.length) numbers = java.util.Arrays.copyOf(numbers, numbers.length * 2);
			numbers[size * 3] = area;
			numbers[size * 3 + 1] = first;
			numbers[size * 3 + 2] = count;
			size++;
		}

		int area(int batch) {
			return numbers[batch * 3];
		}

		int first(int batch) {
			return numbers[batch * 3 + 1];
		}

		int count(int batch) {
			return numbers[batch * 3 + 2];
		}
	}

	/**
	 * Leaves out faces that look away from the player. Gives back how many commands there are after this layer.
	 *
	 * @param times how often to draw each
	 * @param list where the commands go, with room for seven per section
	 */
	static int write(Files.Land land, int layer, Search search, double[] eyes, int times, long list, int count, Batches batches) {
		batches.size = 0;
		boolean seeThrough = land.layers[layer] == Files.SEE_THROUGH;
		int[] draws = land.draws;
		for (int i = 0; i < search.areaCount; i++) {
			int area = search.areas[i], found = search.counts[area];
			Files.Area about = land.areas[area];
			if (found == 0 || about.corners()[layer].length() == 0) continue;
			int first = count, from = (layer * land.areas.length + area) * Files.SECTIONS * Files.SIDES * 4;
			int[] corner = about.corner();
			double x = eyes[0] - corner[0], y = eyes[1] - corner[1], z = eyes[2] - corner[2];
			for (int j = 0; j < found; j++) {
				int place = search.places[area * Files.SECTIONS + j], draw = from + place * Files.SIDES * 4;
				if (seeThrough) {
					draw += ANY * 4;
					if (draws[draw] > 0) put(list, count++, draws[draw], times, draws, draw);
					continue;
				}
				int sides = facing(x, y, z, place);
				// Sides that lie next to each other in memory become one command.
				int indices = 0, start = 0;
				for (int side = 0; side < Files.SIDES; side++, draw += 4) {
					if ((sides & 1 << side) != 0) {
						if (indices == 0) start = draw;
						indices += draws[draw];
					} else if (indices > 0) {
						put(list, count++, indices, times, draws, start);
						indices = 0;
					}
				}
				if (indices > 0) put(list, count++, indices, times, draws, start);
			}
			if (count > first) batches.add(area, first, count - first);
		}
		return count;
	}

	private static void put(long list, int at, int indices, int times, int[] draws, int draw) {
		long command = list + (long) at * COMMAND;
		MemoryUtil.memPutInt(command, indices);
		MemoryUtil.memPutInt(command + 4, times);
		MemoryUtil.memPutInt(command + 8, draws[draw + 1]);
		MemoryUtil.memPutInt(command + 12, draws[draw + 2]);
		MemoryUtil.memPutInt(command + 16, draws[draw + 3]);
	}

	/** Which sides of a section can look at the player: east, up, south, west, north, any, down. */
	private static int facing(double nearX, double nearY, double nearZ, int place) {
		double x = nearX - ((place & 7) << 4), y = nearY - ((place >> 3 & 7) << 4), z = nearZ - ((place >> 6) << 4);
		return (x >= 0 ? 1 : 0) | (y >= 0 ? 1 << 1 : 0) | (z >= 0 ? 1 << 2 : 0) | (x < 16 ? 1 << 3 : 0) | (z < 16 ? 1 << 4 : 0) | 1 << ANY | (y < 16 ? 1 << 6 : 0);
	}
}
