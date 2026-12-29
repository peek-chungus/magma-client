package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AllowanceTest {
	private static final double MS = 1e6, REFRESH = 16.7 * MS;

	private final Allowance allowance = new Allowance();
	private long now;

	/** 60 frames a second with some that take longer. */
	private void work(int seconds, double usual, int everyThis, double slow) {
		for (int i = 1; i <= seconds * 60; i++) allowance.add(now += (long) REFRESH, i % everyThis == 0 ? slow : usual);
	}

	{
		allowance.start(3 * REFRESH, 2 * REFRESH);
	}

	@Test
	void oneSlowFrameNowAndThenIsNotWorthADelay() {
		work(60, 2 * MS, 1800, 20 * MS);
		assertEquals(2 * MS, allowance.get(), 0.5 * MS);
	}

	@Test
	void manySlowFramesAre() {
		work(60, 2 * MS, 20, 12 * MS);
		assertEquals(12 * MS, allowance.get(), 0.5 * MS);
	}

	@Test
	void isEnoughForTheFirstSlowOnesAndForgetsThem() {
		work(1, 2 * MS, 10, 12 * MS);
		assertEquals(12 * MS, allowance.get(), 0.5 * MS);
		work(60, 2 * MS, 100_000, 0);
		assertEquals(2 * MS, allowance.get(), 0.5 * MS);
	}

	@Test
	void staysInsideItsLimits() {
		assertEquals(0, allowance.get());
		work(5, 1e12, 2, -1e12);
		assertTrue(allowance.get() <= 3.1 * REFRESH);
	}
}
