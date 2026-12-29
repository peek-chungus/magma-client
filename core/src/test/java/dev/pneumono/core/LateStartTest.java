package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A game whose graphics card may be the slow part. The game starts a picture when the card starts the one before. Times are in milliseconds. */
class LateStartTest {
	private final LateStart start = new LateStart();
	private double now, cardDone, waited, frame, delay, age;

	private void play(int frames, double game, double card) {
		for (int i = 0; i < frames; i++) {
			double begin = now;
			delay = start.next((long) (waited * 1e6), (long) (frame * 1e6)) / 1e6;
			now += delay;
			double mouse = now;
			now += game;
			waited = Math.max(0, cardDone - now);
			now += waited;
			cardDone = now + card;
			age = cardDone - mouse;
			frame = now - begin;
		}
	}

	@Test
	void waitsBeforeTheMouseIsReadAndNotAfter() {
		play(1, 2, 10);
		play(1, 2, 10);
		assertEquals(20, age, 0.1);
		play(1000, 2, 10);
		assertEquals(10, frame, 0.01, "no frame may get lost");
		assertEquals(13.25, age, 0.1);
	}

	@Test
	void neverWaitsWhenTheGameIsTheSlowPart() {
		play(1000, 10, 2);
		assertEquals(0, delay);
	}

	@Test
	void stopsWhenTheCardIsFastAgain() {
		play(1000, 2, 10);
		assertTrue(delay > 5);
		play(15, 2, 1);
		assertEquals(0, delay, 0.01);
	}
}
