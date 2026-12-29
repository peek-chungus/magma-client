package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefreshesTest {
	private static final double MS = 1e6;

	private final Random random = new Random(5);
	private final Refreshes refreshes = new Refreshes();
	/** The real screen. */
	private double step = 1e9 / 59.94;
	private long start = -3_000_000_000L;
	private long refresh;
	private long last;

	/** A picture comes up some refreshes after the one before, and the message about it is a little late. */
	private void picture(int later, double late) {
		refresh += later;
		long number = refreshes.shown(real() + (long) late);
		assertTrue(number > last, number + " after " + last);
		last = number;
	}

	private long real() {
		return start + (long) (refresh * step);
	}

	private double message() {
		return -Math.log(1 - random.nextDouble()) * 0.05 * MS;
	}

	@Test
	void findsTheRhythmBehindLateMessages() {
		refreshes.start(1e9 / 59);
		for (int i = 0; i < 1000; i++) picture(random.nextInt(50) == 0 ? 2 : 1, random.nextInt(50) == 0 ? random.nextDouble() * 12 * MS : message());
		assertTrue(refreshes.known());
		assertEquals(step, refreshes.step(), 0.003 * MS);
		picture(1, 0);
		for (int ahead = 0; ahead < 3; ahead++) {
			double off = refreshes.time(refreshes.number(0) + ahead) - (real() + ahead * step);
			assertEquals(0, off, 0.1 * MS);
			assertEquals(refreshes.number(0) + ahead, refreshes.after(real() + (long) (ahead * step - 0.2 * MS)));
			assertEquals(refreshes.number(0) + ahead + 1, refreshes.after(real() + (long) (ahead * step + 0.2 * MS)));
		}
	}

	/** Two pictures never share a refresh, so then the message about the first one was late. */
	@Test
	void aLaterMessageCorrectsTheOneBefore() {
		refreshes.start(step);
		for (int i = 0; i < 100; i++) picture(1, message());
		long before = refreshes.number(0);
		refreshes.shown(real() + (long) (1.9 * step));
		assertEquals(before + 2, refreshes.number(0), "so late that it looks like one refresh later");
		refreshes.shown(real() + (long) (2.01 * step));
		assertEquals(before + 2, refreshes.number(0));
		assertEquals(before + 1, refreshes.number(1));
	}

	@Test
	void picturesWithoutARhythm() {
		refreshes.start(step);
		for (int i = 0; i < 500; i++) {
			start += (long) (random.nextDouble() * 12 * MS);
			picture(1, 0);
			assertFalse(refreshes.known());
		}
	}

	/** With G-Sync, a screen shows each picture when it is ready. With an FPS limit just below its refresh rate, that almost looks like a rhythm of its own. */
	@Test
	void aScreenThatWaitsForThePictures() {
		for (double[] rates : new double[][] {{144, 138}, {144, 141}, {165, 160}, {60, 58}}) {
			start = real();
			refresh = last = 0;
			step = 1e9 / rates[1];
			refreshes.start(1e9 / rates[0]);
			int known = 0;
			for (int i = 0; i < 1000; i++) {
				picture(1, message());
				if (refreshes.known()) known++;
			}
			assertTrue(known < 50, "sure of a rhythm after " + known + " of 1000 pictures at " + rates[1] + " FPS on " + rates[0] + " Hz");
		}
	}

	/** Somebody may still wait for a refresh that has its number from before. */
	@Test
	void numbersGoOnWhenItStartsOver() {
		refreshes.start(step);
		for (int i = 0; i < 100; i++) picture(1, message());
		long before = refreshes.number(0);
		int pause = 5000;
		picture(pause, message());
		assertEquals(before + pause, refreshes.number(0), 2);
		assertFalse(refreshes.known(), "after a pause, nothing is sure");
		for (int i = 0; i < 100; i++) picture(1, message());
		assertTrue(refreshes.known());
		// The screen has another refresh rate now, and nobody told
		start = real();
		refresh = 0;
		step *= 1.4;
		for (int i = 0; i < 100; i++) picture(1, message());
	}
}
