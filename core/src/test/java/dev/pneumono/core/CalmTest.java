package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalmTest {
	private static final long MS = 1_000_000;

	private final Calm calm = new Calm(100 * MS, 1000 * MS);
	private long now = Long.MAX_VALUE - 1500 * MS;

	private void frames(int count, long length) {
		for (int i = 0; i < count; i++) calm.frame(now += length);
	}

	@Test
	void beginsAfterASmoothSecond() {
		assertFalse(calm.at(now));
		frames(1, 0);
		frames(9, 100 * MS);
		assertFalse(calm.at(now + 99 * MS));
		assertTrue(calm.at(now + 100 * MS));
		// The clock jumps to negative numbers in here
		frames(100, 10 * MS);
		assertTrue(calm.at(now));
	}

	@Test
	void aLongFrameStartsItOver() {
		frames(200, 10 * MS);
		assertTrue(calm.at(now));
		assertFalse(calm.at(now + 101 * MS), "while the long frame is still going on");
		frames(1, 300 * MS);
		assertFalse(calm.at(now), "in the frame after it, where the game catches up");
		frames(99, 10 * MS);
		assertFalse(calm.at(now));
		frames(1, 10 * MS);
		assertTrue(calm.at(now));
	}
}
