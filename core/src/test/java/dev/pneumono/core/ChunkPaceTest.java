package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChunkPaceTest {
	@Test
	void theFirstChunksComeAsFastAsInTheGame() {
		assertEquals(4, ChunkPace.atOnce(4, 0));
		assertEquals(8, ChunkPace.atOnce(4, 1));
	}

	@Test
	void moreAtATimeFartherAway() {
		int last = 0;
		for (int distance = 0; distance <= 64; distance++) {
			int now = ChunkPace.atOnce(4, distance);
			assertEquals(Math.max(now, last), now, "never fewer than closer by");
			last = now;
		}
		assertEquals(16, last);
	}

	@Test
	void neverLessThanAnotherModAskedFor() {
		assertEquals(100, ChunkPace.atOnce(100, 0));
		assertEquals(100, ChunkPace.atOnce(100, 32));
	}
}
