package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class FarthestFirstTest {
	private static final float[] ODD = {0f, -0f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.MIN_VALUE, -Float.MIN_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, 1, -1};

	private static void check(float[] distances) {
		int[] expected = IntStream.range(0, distances.length).boxed().sorted((a, b) -> Float.compare(distances[b], distances[a])).mapToInt(i -> i).toArray();
		int[] keys = FarthestFirst.keys(distances.length);
		for (int i = 0; i < distances.length; i++) keys[i] = FarthestFirst.key(distances[i]);
		assertArrayEquals(expected, FarthestFirst.sort(distances.length));
	}

	@Test
	void sameOrderAsAStableSort() {
		Random random = new Random(1);
		for (int size : new int[]{0, 1, 2, 3, 20, 47, 48, 49, 50, 255, 256, 257, 1000, 5000, 70000}) {
			for (int kind = 0; kind < 5; kind++) {
				float[] d = new float[size];
				for (int i = 0; i < size; i++) {
					d[i] = switch (kind) {
						case 0 -> random.nextFloat() * 4000;
						case 1 -> random.nextInt(5); // Many ties
						case 2 -> ODD[random.nextInt(ODD.length)];
						case 3 -> Float.intBitsToFloat(random.nextInt());
						default -> size - i; // Already in order
					};
				}
				check(d);
			}
		}
	}
}
