package dev.pneumono.core;

import java.util.Arrays;

/**
 * Orders see-through surfaces from the farthest to the nearest, which the game does for every frame. The result is
 * exactly that of a stable sort with {@code Float.compare(distance[b], distance[a])}, but it only counts bytes and
 * never compares two surfaces, so large lists take a fraction of the time.
 */
public final class FarthestFirst {
	/** Below this, moving neighbours into place is quicker than counting. */
	private static final int SMALL = 48;
	private static final ThreadLocal<FarthestFirst> SCRATCH = ThreadLocal.withInitial(FarthestFirst::new);

	private int[] keys = new int[256], keys2 = new int[256], order2 = new int[256];
	private final int[] counts = new int[4 * 256];

	private FarthestFirst() {}

	/** Room for the distances of this many surfaces. Valid until the thread asks again; pass it to {@link #sort}. */
	public static int[] keys(int size) {
		FarthestFirst s = SCRATCH.get();
		if (s.keys.length < size) {
			int room = Math.max(size, s.keys.length * 2);
			s.keys = new int[room];
			s.keys2 = new int[room];
			s.order2 = new int[room];
		}
		return s.keys;
	}

	/** A number that is smaller, read as unsigned, the larger the distance is. */
	public static int key(float distance) {
		int bits = Float.floatToIntBits(distance);
		return ~(bits ^ (bits >> 31 & 0x7fffffff) ^ 0x80000000);
	}

	/** The positions of the first {@code size} keys from {@link #keys}, farthest first. Equal ones keep their order. */
	public static int[] sort(int size) {
		int[] order = new int[size];
		for (int i = 0; i < size; i++) order[i] = i;
		FarthestFirst s = SCRATCH.get();
		if (sorted(s.keys, size)) return order;
		if (size <= SMALL) {
			insertion(s.keys, order, size);
			return order;
		}
		return s.radix(order, size);
	}

	private static boolean sorted(int[] keys, int size) {
		for (int i = 1; i < size; i++) if (Integer.compareUnsigned(keys[i - 1], keys[i]) > 0) return false;
		return true;
	}

	private static void insertion(int[] keys, int[] order, int size) {
		for (int i = 1; i < size; i++) {
			int key = keys[i], at = order[i], j = i - 1;
			for (; j >= 0 && Integer.compareUnsigned(keys[j], key) > 0; j--) {
				keys[j + 1] = keys[j];
				order[j + 1] = order[j];
			}
			keys[j + 1] = key;
			order[j + 1] = at;
		}
	}

	private int[] radix(int[] order, int size) {
		int[] from = keys, to = keys2, orderFrom = order, orderTo = order2, counts = this.counts;
		Arrays.fill(counts, 0);
		for (int i = 0; i < size; i++) {
			int key = from[i];
			counts[key & 255]++;
			counts[256 + (key >>> 8 & 255)]++;
			counts[512 + (key >>> 16 & 255)]++;
			counts[768 + (key >>> 24)]++;
		}
		for (int pass = 0; pass < 4; pass++) {
			int shift = pass * 8, base = pass * 256;
			if (counts[base + (from[0] >>> shift & 255)] == size) continue; // The same in every key.
			int next = 0;
			for (int i = base; i < base + 256; i++) {
				int count = counts[i];
				counts[i] = next;
				next += count;
			}
			for (int i = 0; i < size; i++) {
				int key = from[i], place = counts[base + (key >>> shift & 255)]++;
				to[place] = key;
				orderTo[place] = orderFrom[i];
			}
			int[] swap = from;
			from = to;
			to = swap;
			swap = orderFrom;
			orderFrom = orderTo;
			orderTo = swap;
		}
		if (orderFrom != order) System.arraycopy(orderFrom, 0, order, 0, size);
		return order;
	}
}
