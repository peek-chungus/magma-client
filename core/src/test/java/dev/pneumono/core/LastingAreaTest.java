package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LastingAreaTest {
	private static final long SECOND = 1_000_000_000L;
	private final LastingArea area = new LastingArea();

	private void is(float left, float top, float right, float bottom) {
		assertArrayEquals(new float[] {left, top, right, bottom}, new float[] {area.left(), area.top(), area.right(), area.bottom()});
	}

	@Test void aLineThatGetsShorterKeepsItsSpaceForAWhile() {
		// The clock may start anywhere, also below 0.
		for (long start : new long[] {0, -5 * SECOND, Long.MAX_VALUE - SECOND}) {
			area.add(0, 0, 80, 10, start);
			area.add(0, 10, 95, 20, start);
			is(0, 0, 95, 20);
			area.add(0, 0, 60, 10, start + 2 * SECOND);
			is(0, 0, 95, 20);
			area.add(0, 0, 60, 10, start + 4 * SECOND);
			is(0, 0, 60, 10);
			area.add(0, 0, 61, 10, start + 4 * SECOND);
			is(0, 0, 61, 10);
			assertTrue(area.shown(start + 6 * SECOND));
			assertFalse(area.shown(start + 8 * SECOND));
		}
	}

	@Test void whatIsGoneForGoodDoesNotCountLater() {
		assertFalse(area.shown(0));
		area.add(0, 0, 300, 300, 0);
		assertFalse(area.shown(4 * SECOND));
		area.add(100, 100, 120, 110, 5 * SECOND);
		is(100, 100, 120, 110);
	}
}
