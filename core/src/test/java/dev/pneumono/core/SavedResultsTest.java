package dev.pneumono.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class SavedResultsTest {
	private static ByteBuffer data(int seed, int length) {
		byte[] bytes = new byte[length];
		new Random(seed).nextBytes(bytes);
		return ByteBuffer.wrap(bytes);
	}

	@Test void comesBackOnTheNextStart(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("new/results.bin");
		SavedResults first = new SavedResults(file, 1 << 20);
		assertNull(first.get(SavedResults.key("a")));
		for (int i = 0; i < 50; i++) first.put(SavedResults.key("shader", "" + i), data(i, i * 4));
		assertEquals(data(7, 28), first.get(SavedResults.key("shader", "7")));
		first.save();

		SavedResults second = new SavedResults(file, 1 << 20);
		for (int i = 0; i < 50; i++) {
			ByteBuffer found = second.get(SavedResults.key("shader", "" + i));
			assertEquals(data(i, i * 4), found);
			assertTrue(found.isDirect());
		}
		assertEquals(50, second.hits());
		assertNull(second.get(SavedResults.key("shader", "50")));
		try (Stream<Path> files = Files.list(file.getParent())) {
			assertEquals(1, files.count(), "temporary files stay behind");
		}
	}

	@Test void keysKeepTheirPartsApart() {
		assertNotEquals(SavedResults.key("ab", "c"), SavedResults.key("a", "bc"));
		assertNotEquals(SavedResults.key("a"), SavedResults.key("a", ""));
		assertEquals(SavedResults.key("a", "b"), SavedResults.key("a", "b"));
	}

	@Test void damageNeverGivesAWrongResult(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("results.bin");
		SavedResults good = new SavedResults(file, 1 << 20);
		for (int i = 0; i < 8; i++) good.put(SavedResults.key("" + i), data(i, 100));
		good.save();
		byte[] whole = Files.readAllBytes(file);
		Random random = new Random(1);
		for (int round = 0; round < 500; round++) {
			byte[] bad = java.util.Arrays.copyOf(whole, random.nextInt(4) == 0 ? random.nextInt(whole.length + 1) : whole.length);
			for (int i = random.nextInt(4); i > 0 && bad.length > 0; i--) bad[random.nextInt(bad.length)] = (byte) random.nextInt();
			Files.write(file, bad);
			SavedResults read = new SavedResults(file, 1 << 20);
			for (int i = 0; i < 8; i++) {
				ByteBuffer found = read.get(SavedResults.key("" + i));
				if (found != null) assertEquals(data(i, 100), found);
			}
			read.put(SavedResults.key("0"), data(0, 100));
			read.save();
			assertEquals(data(0, 100), new SavedResults(file, 1 << 20).get(SavedResults.key("0")));
		}
	}

	@Test void dropsWhatNobodyAskedForWhenItGetsTooLarge(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("results.bin");
		SavedResults first = new SavedResults(file, 10_000);
		for (int i = 0; i < 9; i++) first.put(SavedResults.key("old" + i), data(i, 1000));
		first.save();
		SavedResults second = new SavedResults(file, 10_000);
		assertNotNull(second.get(SavedResults.key("old3")));
		for (int i = 0; i < 6; i++) second.put(SavedResults.key("new" + i), data(i, 1000));
		second.save();
		assertTrue(Files.size(file) <= 10_000);
		SavedResults third = new SavedResults(file, 10_000);
		assertNotNull(third.get(SavedResults.key("old3")));
		for (int i = 0; i < 6; i++) assertNotNull(third.get(SavedResults.key("new" + i)));
	}
}
