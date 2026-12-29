package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PingEstimateTest {
	private static final long SECOND = 1_000_000_000L;
	private final PingEstimate ping = new PingEstimate();

	/** What the game's server does: it asks every 15 seconds, and tells everyone its numbers every 30. */
	private void play(int delay, int seconds, long listed, int off) {
		ping.connect();
		ping.join(0);
		int average = 0;
		for (int s = 0; s <= seconds; s++) {
			long now = s * SECOND;
			if (s > 0 && s % 15 == 0) {
				ping.answered(now);
				average = (average * 3 + delay) / 4;
			}
			if (s % 30 == 0) ping.told(average, listed, now + SECOND / 2);
			if (s < 30) continue;
			assertEquals(delay, ping.get(listed, now + SECOND / 2), off, "after " + s + " seconds");
		}
	}

	@Test void theNumberIsRightFromTheFirstOneOn() {
		for (int delay : new int[] {20, 50, 150, 400}) {
			play(delay, 600, 0, 4);
			play(delay, 600, delay + 7, 4);
		}
	}

	@Test void untilThenTheListOfServersKnows() {
		ping.connect();
		ping.join(0);
		assertEquals(-1, ping.get(0, SECOND));
		assertEquals(43, ping.get(43, SECOND));
		ping.told(0, 43, SECOND);
		assertEquals(43, ping.get(43, SECOND));
		assertEquals(-1, ping.get(0, SECOND));
		assertEquals(0, ping.get(43, 61 * SECOND), "a server in the same house has a delay of 0");
	}

	@Test void aServerThatSaysTheRealDelayAtOnceIsBelieved() {
		ping.connect();
		ping.join(0);
		ping.answered(15 * SECOND);
		ping.told(80, 78, 30 * SECOND);
		assertEquals(80, ping.get(78, 30 * SECOND));
	}

	/** The server has not got the last answer yet, so its number does not have it in it. */
	@Test void anAnswerOnItsWayDoesNotCount() {
		ping.connect();
		ping.join(0);
		ping.answered(15 * SECOND);
		ping.answered(30 * SECOND);
		ping.told(50, 0, 30 * SECOND + 1_000_000);
		assertEquals(200, ping.get(0, 31 * SECOND));
	}

	/** Behind one address there can be many servers, and each of them starts at 0 again. */
	@Test void anotherServerBehindTheSameAddressStartsAgain() {
		play(100, 300, 0, 4);
		ping.join(300 * SECOND);
		assertEquals(-1, ping.get(0, 300 * SECOND));
		ping.told(0, 0, 301 * SECOND);
		ping.answered(315 * SECOND);
		ping.told(25, 0, 330 * SECOND);
		assertEquals(100, ping.get(0, 330 * SECOND));
	}

	/** Some servers say -1 for players they know nothing about. */
	@Test void lessThanNothingIsUnknown() {
		ping.connect();
		ping.join(0);
		ping.answered(15 * SECOND);
		ping.told(-1, 0, 30 * SECOND);
		assertEquals(-1, ping.get(0, 90 * SECOND));
	}
}
