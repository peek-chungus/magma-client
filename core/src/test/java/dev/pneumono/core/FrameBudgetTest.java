package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FrameBudgetTest {
	private static final long MS = 1_000_000;

	/** How many jobs of this length fit in one frame. */
	private static int jobs(FrameBudget budget, long lastFrame, long job) {
		long now = 5;
		budget.start(now, lastFrame);
		int done = 0;
		while (budget.allows(now)) {
			done++;
			now += job;
		}
		return done;
	}

	@Test
	void takesItsShareOfTheFrame() {
		FrameBudget budget = new FrameBudget(4, MS, 4 * MS);
		assertEquals(20, jobs(budget, 8 * MS, MS / 10));
		assertEquals(10, jobs(budget, MS, MS / 10), "short frames still get the least time");
		assertEquals(40, jobs(budget, 500 * MS, MS / 10), "a long freeze is not followed by another one");
	}

	@Test
	void oneJobAlwaysGoes() {
		FrameBudget budget = new FrameBudget(4, MS, 4 * MS);
		assertEquals(1, jobs(budget, 0, 50 * MS));
		assertEquals(1, jobs(budget, 0, 50 * MS), "also in the next frame");
	}

	@Test
	void worksWhenTheClockIsNegative() {
		FrameBudget budget = new FrameBudget(4, MS, 4 * MS);
		budget.start(Long.MAX_VALUE - 10, 0);
		assertEquals(true, budget.allows(Long.MAX_VALUE - 10));
		assertEquals(true, budget.allows(Long.MIN_VALUE + 10));
		assertEquals(false, budget.allows(Long.MIN_VALUE + 2 * MS));
	}
}
