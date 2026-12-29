package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Plays a game, a graphics card and a screen in made-up time, and looks at the pictures. Times are in milliseconds. */
class LastMomentTest {
	private static final int IMAGES = 3;

	private record Message(double at, long id) {}

	private final Random random = new Random(7);
	private final LastMoment plan = new LastMoment();
	private final Queue<Message> done = new ArrayDeque<>(), shown = new ArrayDeque<>();
	private final double[] finished = new double[64], up = new double[64];

	/** The computer: the refresh rate that the monitor states, the real time between two refreshes, and the work of the game and of the card for a picture. */
	private double stated, step, game = 2, card = 2;
	/** How long before a refresh a picture has to be ready. */
	private double deadline = 0.3;
	/** How often the game freezes for up to 300 ms, how often a frame takes 6 ms more, how often a message comes up to 20 ms late, and how often it is nonsense. */
	private double freezes, slow, late, wrong;
	private int fpsLimit;
	private boolean planned = true, tellsWhenDone;

	private double now = 1000, cardFree, nextTick, lastMouse, lastUp;
	private long id;
	private final FramePacer pacer = new FramePacer();
	private boolean held;

	/** The pictures of the last {@link #play}: how old the mouse movement on them is, how evenly the camera turns, and refreshes without a new one. */
	private double age, uneven, missed, fps, longestWait;

	{
		screen(60);
	}

	@Test
	void picturesAreNewerAndNoneIsLost() {
		planned = false;
		play(20);
		assertEquals(32, age, 1, "two finished pictures stand in line");
		assertTrue(uneven > 1.5, "turning is uneven by " + uneven);
		planned = true;
		play(40);
		assertTrue(age < 7, age + " ms old");
		assertTrue(uneven < 0.1, "turning is uneven by " + uneven);
		assertTrue(missed < 0.003, missed * 1000 + " of 1000 refreshes without a new picture");
	}

	@Test
	void fastScreen() {
		screen(144);
		step = 1000 / 143.9;
		game = 1;
		play(40);
		assertTrue(age < 6, age + " ms old");
		assertTrue(missed < 0.004, missed * 1000 + " of 1000 refreshes without a new picture");
	}

	/** Windows puts a window that isn't in fullscreen on the desktop first, and takes the picture for that much earlier. */
	@Test
	void findsOutHowEarlyAPictureHasToBeReady() {
		deadline = 14;
		play(60);
		assertTrue(age < 27, age + " ms old");
		assertTrue(missed < 0.01, missed * 1000 + " of 1000 refreshes without a new picture");
	}

	@Test
	void neverWaitsWhenTheCardIsTooSlow() {
		card = 20;
		play(20);
		assertEquals(50, fps, 1);
		play(1);
		assertEquals(0, longestWait, 0.001);
	}

	/** Some drivers only know when a picture is done. */
	@Test
	void neverWaitsWhenNobodyTellsWhenPicturesAreShown() {
		tellsWhenDone = true;
		play(20);
		assertEquals(0, longestWait, 0.001);
		assertEquals(60, fps, 0.5);
	}

	@Test
	void lateMessagesAndFreezes() {
		late = 0.01;
		freezes = 0.003;
		play(60);
		assertTrue(age < 12, age + " ms old");
		assertTrue(longestWait <= 2 * step, "waited " + longestWait);
	}

	@Test
	void anFpsLimitKeepsItsFps() {
		screen(144);
		fpsLimit = 120;
		play(30);
		assertEquals(120, fps, 1);
		assertTrue(age < 8, age + " ms old");
	}

	/** A frame that takes long now and then must not make all pictures older, when some refreshes get no new picture anyway. */
	@Test
	void anFpsLimitAndSlowFrames() {
		fpsLimit = 50;
		slow = 0.01;
		play(120);
		assertEquals(50, fps, 1);
		assertTrue(age < 9, age + " ms old");
	}

	/** Then pictures come slower than before, but that is no reason to stop. */
	@Test
	void theFpsLimitChanges() {
		play(10);
		fpsLimit = 40;
		play(4);
		assertTrue(plan.on(), plan::toString);
		assertEquals(40, fps, 1);
		fpsLimit = 0;
		play(4);
		assertTrue(plan.on(), plan::toString);
		assertEquals(60, fps, 0.5);
	}

	/** What is left from the last screen must not make the game wait for a time far away. */
	@Test
	void anotherScreen() {
		screen(144);
		play(30);
		screen(60);
		// So that the card still works on one picture when the next one begins
		game = 8;
		card = 11;
		play(3);
		assertTrue(longestWait < step * 1.2, "waited " + longestWait);
		play(20);
		assertTrue(age < 28, age + " ms old");
		assertEquals(60, fps, 0.5);
	}

	/** Nobody may tell about a new refresh rate. */
	@Test
	void theScreenBecomesSlower() {
		screen(144);
		play(20);
		step = 1000 / 60.0;
		play(20);
		assertTrue(longestWait <= 2 * step, "waited " + longestWait);
		assertEquals(60, fps, 1);
	}

	/** Whatever happens to the computer, and whatever it tells, the game must not stand still. */
	@Test
	void neverWaitsLongerThanTwoRefreshes() {
		wrong = 0.001;
		for (int i = 0; i < 1000; i++) {
			if (random.nextInt(4) == 0) screen(50 + random.nextInt(200));
			if (random.nextInt(4) == 0) step = 1000.0 / (50 + random.nextInt(200));
			game = random.nextDouble() * 8;
			card = random.nextDouble() * 12;
			deadline = random.nextDouble() * step;
			freezes = random.nextDouble() * 0.02;
			late = random.nextDouble() * 0.05;
			fpsLimit = random.nextInt(3) == 0 ? 50 + random.nextInt(200) : 0;
			tellsWhenDone = random.nextInt(10) == 0;
			play(random.nextDouble() * 3);
			assertTrue(longestWait < 2.06 * 1000 / stated, "waited " + longestWait + " at " + stated + " Hz");
		}
	}

	private void play(double seconds) {
		double start = now;
		age = uneven = missed = longestWait = 0;
		int count = 0;
		while (now < start + seconds * 1000) {
			id++;
			// The game has three images, and works on a picture while the card draws the one before
			now = Math.max(now, Math.max(finished[at(id - 2)], up[at(id - IMAGES + 1)])) + 0.05;
			waitUntil(tell() ? plan.begin(id, nanos(now), held) : 0);
			if (now >= nextTick) {
				now += 3 * near(0.25);
				nextTick = Math.max(nextTick + 50, now - 500);
			}
			waitUntil(tell() ? plan.mouse(nanos(now), 0, true) : 0);
			double mouse = now;
			now += game * near(0.12);
			if (random.nextDouble() < freezes) now += random.nextDouble() * 300;
			if (slow > 0 && random.nextDouble() < slow) now += 6;
			if (planned) plan.sent(id, nanos(now), (int) (id % IMAGES));
			finished[at(id)] = cardFree = Math.max(now, cardFree) + card * near(0.08);
			up[at(id)] = Math.ceil((Math.max(finished[at(id)] + deadline, up[at(id - 1)] + step / 2)) / step) * step;
			done.add(new Message(finished[at(id)] + lateness(), id));
			shown.add(new Message((tellsWhenDone ? finished[at(id)] : up[at(id)]) + lateness(), id));
			held = false;
			if (fpsLimit > 0) {
				double next = pacer.begin(nanos(now), fpsLimit) / 1e6;
				pacer.end();
				held = next > now + 0.1;
				now = Math.max(now, next);
			}
			// What happened in the first half was learning
			if (now > start + seconds * 500) {
				count++;
				age += up[at(id)] - mouse;
				uneven += Math.abs(mouse - lastMouse - (up[at(id)] - lastUp));
				missed += Math.max(0, Math.rint((up[at(id)] - lastUp) / step) - 1);
			}
			lastMouse = mouse;
			lastUp = up[at(id)];
		}
		age /= count;
		uneven /= count;
		fps = count / (seconds / 2);
		missed /= count;
	}

	private void screen(double hz) {
		stated = hz;
		step = 1000 / hz;
		plan.start(step * 1e6);
	}

	private void waitUntil(long until) {
		longestWait = Math.max(longestWait, until / 1e6 - now);
		now = Math.max(now, until / 1e6);
	}

	/** Tells what has happened by now. Returns whether frames are planned at all. */
	private boolean tell() {
		for (; !done.isEmpty() && done.peek().at <= now; done.poll()) plan.done(done.peek().id, nanos(done.peek().at));
		for (; !shown.isEmpty() && shown.peek().at <= now; shown.poll()) plan.shown(shown.peek().id, random.nextDouble() < wrong ? random.nextLong() : nanos(shown.peek().at));
		return planned;
	}

	private double lateness() {
		return -Math.log(1 - random.nextDouble()) * 0.05 + (random.nextDouble() < late ? random.nextDouble() * 20 : 0);
	}

	private double near(double spread) {
		return Math.exp(random.nextGaussian() * spread);
	}

	private static long nanos(double ms) {
		return (long) (ms * 1e6);
	}

	private int at(long id) {
		return (int) (id & 63);
	}
}
