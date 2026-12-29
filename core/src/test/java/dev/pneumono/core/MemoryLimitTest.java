package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemoryLimitTest {
	private static final long MB = 1 << 20;
	private static final double LOOK = 0.25;

	private final MemoryLimit limit = new MemoryLimit(1024 * MB, 4096 * MB, 3, 512 * MB);
	private long used;
	private int cleanUps;

	/** A game that keeps this much and throws away this much per second, with a Java that cleans up at the limit. Returns the last limit. */
	private long play(long kept, long perSecond, double seconds) {
		long now = 0;
		boolean cleaned = false;
		for (double t = 0; t < seconds; t += LOOK) {
			now = limit.next(used, cleaned, LOOK);
			used += (long) (perSecond * LOOK);
			cleaned = used > now;
			if (cleaned) {
				used = kept;
				cleanUps++;
			}
		}
		return now;
	}

	@Test
	void staysAtTheFirstLimitUntilTheFirstCleanUp() {
		assertEquals(1024 * MB, limit.next(300 * MB, false, LOOK));
		assertEquals(1024 * MB, limit.next(900 * MB, false, LOOK));
	}

	@Test
	void neverMoreThanJavaMayTake() {
		assertEquals(512 * MB, new MemoryLimit(1024 * MB, 512 * MB, 3, 512 * MB).next(MB, false, LOOK));
		assertEquals(4096 * MB, limit.next(3900 * MB, true, LOOK));
	}

	@Test
	void aCalmGameGetsLittleRoom() {
		long calm = play(600 * MB, 20 * MB, 300);
		assertEquals(600 * 9 / 8 + 96 + 256, calm / MB);
	}

	@Test
	void aBusyGameGetsMoreButNotEverything() {
		long busy = play(600 * MB, 150 * MB, 60);
		assertEquals(600 * 9 / 8 + 96 + 450, busy / MB, 10);
		long wild = play(600 * MB, 900 * MB, 60);
		assertEquals(600 * 9 / 8 + 96 + 512, wild / MB);
	}

	@Test
	void cleaningUpStaysRare() {
		play(600 * MB, 100 * MB, 10);
		cleanUps = 0;
		play(600 * MB, 100 * MB, 60);
		assertTrue(cleanUps <= 20, cleanUps + " times in a minute");
	}

	@Test
	void aGameThatKeepsMoreGetsItWithinThreeCleanUps() {
		play(600 * MB, 100 * MB, 60);
		for (int i = 0; i < 3; i++) limit.next(2000 * MB, true, LOOK);
		assertTrue(limit.next(2000 * MB, false, LOOK) > 2300 * MB);
	}

	@Test
	void aBurstWhileCleaningUpIsNotKept() {
		long before = play(600 * MB, 100 * MB, 60);
		assertTrue(limit.next(2200 * MB, true, LOOK) <= before, "only the room may grow for a burst, not what counts as kept");
	}

	@Test
	void shrinksSlowly() {
		for (int i = 0; i < 3; i++) limit.next(2000 * MB, true, LOOK);
		long before = limit.next(2000 * MB, false, LOOK);
		for (int i = 0; i < 3; i++) limit.next(500 * MB, true, LOOK);
		long soon = limit.next(500 * MB, false, LOOK);
		assertTrue(soon > before * 9 / 10 && soon < before, before / MB + " to " + soon / MB);
		assertTrue(play(500 * MB, 20 * MB, 60) < 1000 * MB);
	}
}
