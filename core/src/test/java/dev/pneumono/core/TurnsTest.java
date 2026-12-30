package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TurnsTest {
	/** Plays frames that write now and then, before they start or between two things they draw, with a card that is always as slow as it can be. */
	@Test
	void neverWritesWhatTheCardMayStillRead() {
		Random random = new Random(5);
		for (int behind = 1; behind <= 5; behind++) {
			Turns turns = new Turns();
			int[] readBy = new int[behind + 2];
			Arrays.fill(readBy, Integer.MIN_VALUE);
			int place = 0, written = -1;
			for (int frame = 0; frame < 20_000; frame++) {
				boolean busy = frame / 100 % 2 == 0;
				for (int step = 0; step < 4; step++) {
					// The card has finished everything up to this frame. A new frame only starts once one more is done.
					int done = frame - behind - (step == 0 ? 1 : 0);
					if (busy ? random.nextInt(3) > 0 : random.nextInt(8) == 0) {
						place = turns.next(frame, behind);
						if (written != frame) assertTrue(readBy[place] <= done, "place " + place + " is overwritten in frame " + frame + ", but frame " + readBy[place] + " reads it");
						written = frame;
					}
					if (step > 0) readBy[place] = frame;
				}
			}
		}
	}

	@Test
	void staysInOnePlaceForAFrame() {
		Turns turns = new Turns();
		int first = turns.next(7, 2);
		assertEquals(first, turns.next(7, 2));
		assertTrue(turns.next(8, 2) != first);
	}
}
