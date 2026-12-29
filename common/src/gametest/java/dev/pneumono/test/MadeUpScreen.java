package dev.pneumono.test;

import dev.pneumono.client.InputDelay;

import java.util.ArrayDeque;
import java.util.concurrent.locks.LockSupport;

/** A screen with only 10 refreshes per second, which every computer can keep up with, also when each frame has to wait for a tick of the test. Up to two finished pictures stand in line for it. */
final class MadeUpScreen implements InputDelay.Screen {
	private static final long STEP = 100_000_000, WORK_OF_THE_CARD = 5_000_000;

	private record Picture(long id, long mouse, long done, long up) {}

	private final long start = System.nanoTime();
	private final ArrayDeque<Picture> line = new ArrayDeque<>();
	private long picture = InputDelay.picture();
	/** The last look at a picture is right before the graphics card gets it, and the one before that right before the game reads the mouse. */
	private long sent;
	private long mouse;
	private long lastUp;
	private double total;
	private int shown;

	@Override
	public float refreshRate() {
		return 10;
	}

	@Override
	public void waitForPlace() {
		takeNew();
		for (tell(); line.size() > 1; tell()) LockSupport.parkNanos(line.peek().up - System.nanoTime());
	}

	@Override
	public void look() {
		takeNew();
		mouse = sent;
		sent = System.nanoTime();
		tell();
	}

	private void takeNew() {
		if (InputDelay.picture() == picture) return;
		long done = sent + WORK_OF_THE_CARD;
		lastUp = Math.max(lastUp + 1, (done - start) / STEP + 1);
		if (mouse != 0) line.add(new Picture(picture, mouse, done, start + lastUp * STEP));
		picture = InputDelay.picture();
	}

	private void tell() {
		long now = System.nanoTime();
		for (Picture p : line) if (p.done <= now) InputDelay.done(p.id, p.done);
		while (!line.isEmpty() && line.peek().up <= now) {
			Picture p = line.poll();
			InputDelay.shown(p.id, p.up);
			total += p.up - p.mouse;
			shown++;
		}
	}

	/** From the mouse to the screen, in milliseconds. Average since the last call. */
	double age() {
		double average = total / 1e6 / shown;
		total = shown = 0;
		return average;
	}
}
