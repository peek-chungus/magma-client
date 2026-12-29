package dev.pneumono.core;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class SavedSetTest {
	private static final long MODS = 0x1234567890L, OTHER_MODS = -5;

	private final Map<String, byte[]> results = new HashMap<>();
	@TempDir Path dir;
	private Path file;

	@BeforeEach void make() {
		file = dir.resolve("new/set.bin");
		for (int i = 0; i < 30; i++) {
			byte[] bytes = new byte[i * 7];
			new Random(i).nextBytes(bytes);
			results.put("a.Name$" + i + "é", bytes);
		}
	}

	/** One start of the game that uses the set if it can and otherwise makes one if that is of use. Returns whether it used one. */
	private boolean play(long mods, boolean endsWell) throws IOException {
		SavedSet set = new SavedSet(file);
		set.read();
		boolean used = set.take(mods);
		if (used) for (String name : results.keySet()) assertEquals(ByteBuffer.wrap(results.get(name)), set.get(name));
		if (endsWell) {
			if (used) set.giveBack();
			else if (set.wanted(mods)) set.save(mods, results);
		}
		return used;
	}

	@Test void comesBackInEveryLaterStart() throws IOException {
		assertFalse(play(MODS, true));
		for (int i = 0; i < 3; i++) assertTrue(play(MODS, true));
		try (Stream<Path> files = Files.list(file.getParent())) {
			assertEquals(1, files.count(), "something stays behind");
		}
		SavedSet set = new SavedSet(file);
		set.read();
		assertEquals(30, set.size());
		assertTrue(set.has("a.Name$3é"));
		assertFalse(set.has("a.Name$30"));
		assertNull(set.get("a.Name$30"));
		assertFalse(set.wanted(MODS), "the file has that set already");
	}

	@Test void cleansUpAfterAGameThatWasKilledWhileItWrote() throws IOException {
		play(MODS, true);
		Path killed = Files.createTempFile(file.getParent(), "set.bin", ".tmp"), running = Files.createTempFile(file.getParent(), "set.bin", ".tmp");
		Path other = Files.createTempFile(file.getParent(), "other.bin", ".tmp");
		for (Path old : List.of(killed, other)) Files.setLastModifiedTime(old, FileTime.from(Instant.now().minus(Duration.ofDays(1))));
		play(OTHER_MODS, true);
		assertFalse(Files.exists(killed), "a part of a set stays behind for ever");
		assertTrue(Files.exists(running), "another game could be writing this one right now");
		assertTrue(Files.exists(other), "this belongs to another file");
		assertTrue(play(OTHER_MODS, true));
	}

	@Test void otherModsMakeAnotherSet() throws IOException {
		play(MODS, true);
		assertFalse(play(OTHER_MODS, true));
		assertTrue(play(OTHER_MODS, true));
		assertFalse(play(MODS, true));
		assertTrue(play(MODS, true));
	}

	@Test void aBadEndMakesTheNextStartDoWithout() throws IOException {
		play(MODS, true);
		assertTrue(play(MODS, false));
		assertFalse(play(MODS, true));
		assertTrue(play(MODS, true));
		// It ended well in between, so this is a first time again.
		assertTrue(play(MODS, false));
		assertFalse(play(MODS, true));
		assertTrue(play(MODS, true));
	}

	@Test void twoBadEndsAreEnough() throws IOException {
		play(MODS, true);
		assertTrue(play(MODS, false));
		assertFalse(play(MODS, true));
		assertTrue(play(MODS, false));
		for (int i = 0; i < 3; i++) assertFalse(play(MODS, true));
		SavedSet set = new SavedSet(file);
		assertFalse(set.wanted(MODS));
		assertNotNull(set.failure(MODS));
		// Until a mod is updated.
		assertNull(set.failure(OTHER_MODS));
		assertFalse(play(OTHER_MODS, true));
		assertTrue(play(OTHER_MODS, true));
	}

	@Test void failingToMakeOneCountsToo() throws IOException {
		SavedSet set = new SavedSet(file);
		assertTrue(set.wanted(MODS));
		set.fail(MODS, "out of time");
		assertEquals("out of time", set.failure(MODS));
		assertTrue(set.wanted(MODS));
		set.fail(MODS, "out of time");
		assertFalse(set.wanted(MODS));
	}

	@Test void aCrashThatNeverUsedTheSetChangesNothing() throws IOException {
		play(MODS, true);
		assertFalse(play(OTHER_MODS, false));
		assertTrue(play(MODS, true));
	}

	@Test void twoGamesAtOnce() throws IOException {
		play(MODS, true);
		SavedSet first = new SavedSet(file), second = new SavedSet(file);
		first.read();
		second.read();
		assertTrue(first.take(MODS));
		assertFalse(second.take(MODS));
		assertTrue(second.wanted(MODS));
		second.save(MODS, results);
		assertThrows(IOException.class, first::giveBack);
		assertTrue(play(MODS, true));
	}

	@Test void aDamagedFileInUseIsNoProblem() throws IOException {
		Path inUse = file.resolveSibling("set.bin.in-use");
		play(MODS, true);
		Files.write(inUse, new byte[3]);
		assertTrue(play(MODS, true));
		assertTrue(play(MODS, false));
		Files.write(inUse, new byte[0]);
		assertFalse(play(MODS, true));
		assertTrue(play(MODS, true));
	}

	@Test void damageMeansNone() throws IOException {
		play(MODS, true);
		byte[] whole = Files.readAllBytes(file);
		Random random = new Random(1);
		for (int round = 0; round < 500; round++) {
			byte[] bad = random.nextInt(4) == 0 ? Arrays.copyOf(whole, random.nextInt(whole.length)) : whole.clone();
			if (bad.length > 0) bad[random.nextInt(bad.length)] ^= (byte) (1 << random.nextInt(8));
			Files.write(file, bad);
			SavedSet set = new SavedSet(file);
			set.read();
			assertEquals(0, set.size());
			assertFalse(set.take(MODS));
			assertTrue(set.wanted(MODS), "a damaged file is as good as none");
		}
		assertFalse(play(MODS, true));
		assertTrue(play(MODS, true));
	}
}
