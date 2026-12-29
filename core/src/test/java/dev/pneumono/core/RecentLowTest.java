package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class RecentLowTest {
	private static final long MS = 1_000_000;
	private final RecentLow low = new RecentLow();
	private long now = 7;

	private void frames(int count, long nanos) {
		for (int i = 0; i < count; i++) low.record(now += nanos, nanos);
	}

	@Test void averagesTheSlowestHundredth() {
		// Each second: 198 frames of 5 ms and one of 10 ms. The slowest 9 of 995 are five of 10 ms and four of 5 ms.
		for (int second = 0; second < 5; second++) {
			frames(198, 5 * MS);
			frames(1, 10 * MS);
		}
		assertEquals(9 / 0.070, low.get(), 0.01);
	}

	@Test void agreesWithTheBenchmarkOnUnevenFrames() {
		Random random = new Random(3);
		FrameStats all = new FrameStats(100_000);
		int changes = 0;
		while (changes < 5) {
			long frame = MS / 2 + (long) (Math.pow(random.nextDouble(), 8) * 30 * MS);
			double before = low.get();
			low.record(now += frame, frame);
			all.record(frame);
			if (low.get() != before) changes++;
		}
		assertEquals(all.summarize().onePercentLow(), low.get(), low.get() * 0.01);
	}

	@Test void standsStillWithinASecond() {
		frames(200, 5 * MS);
		double first = low.get();
		assertEquals(200, first, 0.01);
		frames(1, 300 * MS);
		frames(100, 5 * MS);
		assertEquals(first, low.get());
		frames(100, 5 * MS);
		assertTrue(low.get() < 10, "a long frame must show once its second is over");
	}

	@Test void forgetsAStutterAfterFiveSeconds() {
		frames(1, 500 * MS);
		frames(100, 5 * MS);
		assertTrue(low.get() < 200);
		frames(4 * 200, 5 * MS);
		assertTrue(low.get() < 200);
		frames(200, 5 * MS);
		assertEquals(200, low.get(), 0.01);
	}

	@Test void saysNothingBeforeTheFirstSecondAndAfterClearing() {
		frames(199, 5 * MS);
		assertEquals(0, low.get());
		frames(1, 5 * MS);
		assertEquals(200, low.get(), 0.01);
		low.clear();
		assertEquals(0, low.get());
		frames(1, 0);
		frames(1, Long.MAX_VALUE / 4);
		assertEquals(0, low.get(), 0.01);
	}
}
