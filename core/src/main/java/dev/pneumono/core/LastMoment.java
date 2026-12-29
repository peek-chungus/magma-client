package dev.pneumono.core;

import java.util.Arrays;

/**
 * Decides when a frame begins and when it reads the mouse, so that its picture is ready just before the screen wants it. Else finished
 * pictures stand in line for the screen, and each one in line makes all of them a whole refresh older.
 * It learns from the last pictures how long one takes. When slow ones come often, the next frames begin earlier. When the game or the
 * graphics card can't keep up with the screen, or the screen has no steady rhythm, no frame ever waits.
 * Frames have the number of their picture, which goes up by one. All times are in nanoseconds of the same clock.
 */
public final class LastMoment {
	private static final int SIZE = 16;
	/** After this many more pictures it is clear which refresh one got. */
	private static final int SURE = 2;
	/** For times that are a little off, and for a system that wakes the game up a little late. */
	private static final double MARGIN = 400_000;

	private final long[] ids = new long[SIZE];
	private final double[] prepared = new double[SIZE];
	private final long[] mouse = new long[SIZE];
	private final long[] sent = new long[SIZE];
	private final long[] done = new long[SIZE];
	private final long[] shown = new long[SIZE];
	private final int[] image = new int[SIZE];
	/** The refresh that a picture was meant for, and the one it got. */
	private final long[] wanted = new long[SIZE];
	private final long[] got = new long[SIZE];
	private final boolean[] planned = new boolean[SIZE];

	private final Refreshes screen = new Refreshes();
	private final Deadline deadline = new Deadline();
	/** Time for what a frame does before it reads the mouse, and from there until the graphics card is done. */
	private final Allowance before = new Allowance(), after = new Allowance();
	/** Averages: all work of the game for a frame, the part of it after the mouse, the graphics card's work, and from the mouse until that is done. */
	private double game, drawing, card, usual;
	/** Averages: how long finished pictures wait for the screen, and the time between two pictures, now and before frames waited. */
	private double ahead, between, normal;

	private long id;
	private long begun;
	private long lastShown;
	private boolean on;
	/** How long before the refresh the mouse is read, and how long before that the frame begins. */
	private double lead, early;
	private double late;
	private boolean paused;
	private long pausedUntil;
	private double pause;
	private double age;

	/** The window, the screen or a setting is new. @param step time between two refreshes that the monitor states */
	public synchronized void start(double step) {
		screen.start(step);
		deadline.start(step);
		// Beginning early costs much less than reading the mouse early
		after.start(step * 3, step * 2);
		before.start(step, step * 6);
		Arrays.fill(ids, 0);
		game = drawing = card = usual = ahead = late = 0;
		between = step;
		lastShown = 0;
		on = paused = false;
		pause = 5e9;
	}

	/** Whether frames wait. */
	public synchronized boolean on() {
		return on;
	}

	/** How old the mouse movement on the screen is, on average. */
	public synchronized double age() {
		return age;
	}

	/**
	 * A frame is about to begin.
	 * @param heldBack an FPS limit made it wait
	 * @return when to begin, which may be now
	 */
	public synchronized long begin(long id, long now, boolean heldBack) {
		int i = at(this.id = id);
		ids[i] = id;
		mouse[i] = sent[i] = done[i] = shown[i] = wanted[i] = got[i] = 0;
		planned[i] = false;
		begun = now;
		decide(now);
		if (!on) return now;
		// Fewer pictures because of an FPS limit are not a sign that waiting does harm
		normal = heldBack ? Math.max(between, screen.step()) : Math.min(normal, Math.max(between, screen.step()));
		wanted[i] = Math.max(place(id - 1, now) + 1, screen.after(now + (long) (heldBack ? lead + early : usual + deadline.tooShort())));
		return begun = soon(now, screen.time(wanted[i]) - (long) (lead + early));
	}

	/**
	 * The frame did everything that comes before it reads the mouse.
	 * @param waited how much of the time since its begin it had to wait for something
	 * @param playing whether it reads the mouse now. In a menu it already did
	 * @return when to read the mouse, which may be now
	 */
	public synchronized long mouse(long now, long waited, boolean playing) {
		int i = at(id);
		prepared[i] = Math.min(Math.max(0, now - begun - waited), screen.step() * 4);
		before.add(now, prepared[i]);
		mouse[i] = now;
		if (!on || ids[i] != id) return now;
		planned[i] = true;
		// By now more may be known about the pictures before this one
		wanted[i] = Math.max(wanted[i], place(id - 1, now) + 1);
		return mouse[i] = playing ? soon(now, screen.time(wanted[i]) - (long) lead) : now;
	}

	/** There is a picture for every refresh, so waiting for longer than two can't be right. Whatever happens, the game must not stand still. */
	private long soon(long now, long until) {
		return Math.clamp(until, now, now + (long) (screen.step() * 2));
	}

	/** The graphics card got the work of a frame. @param which image it draws on */
	public synchronized void sent(long id, long time, int which) {
		if (!has(id)) return;
		sent[at(id)] = time;
		image[at(id)] = which;
	}

	/** The graphics card had finished a picture by this time. Can be told more than once, and the earliest counts. */
	public synchronized void done(long id, long time) {
		int i = at(id);
		if (has(id) && (done[i] == 0 || time < done[i])) done[i] = time;
	}

	/** The screen shows a picture since this time. Has to be told in order. */
	public synchronized void shown(long id, long time) {
		int i = at(id);
		if (!has(id) || id <= lastShown || mouse[i] == 0) return;
		if (has(lastShown)) between += (Math.min((double) (time - shown[at(lastShown)]) / (id - lastShown), screen.step() * 3) - between) / 32;
		lastShown = id;
		shown[i] = time;
		got[i] = screen.shown(time);
		age += (screen.time(got[i]) - mouse[i] - age) / 32;
		if (sent[i] != 0 && done[i] != 0) learn(i, time);
		// What the next pictures say about their refresh can correct what this one says
		for (int ago = 1; ago <= SURE && screen.has(ago + 1) && has(id - ago) && shown[at(id - ago)] != 0; ago++) {
			i = at(id - ago);
			got[i] = screen.number(ago);
			if (ago == SURE && planned[i] && done[i] != 0) judge(i, time);
		}
	}

	private void learn(int i, long now) {
		ahead += (Math.clamp(shown[i] - done[i], -screen.step(), screen.step()) - ahead) / 32;
		// The message that it was done can be late, but it was done in time for its refresh
		double end = Math.min(done[i], screen.time(got[i]) - deadline.tooShort()), most = screen.step() * 4;
		double work = Math.min(sent[i] - mouse[i], most), cardWork = Math.clamp(end - free(i), 0, most);
		game += (prepared[i] + work - game) / 32;
		drawing += (work - drawing) / 32;
		card += (cardWork - card) / 32;
		if (work + cardWork < screen.step() * 3) {
			// Else it was a freeze that no line of pictures could hide
			after.add(now, work + cardWork);
			usual += (work + cardWork - usual) / 32;
		}
	}

	/** Since when the graphics card could work on a picture. It may have been busy before that, or the image was still on the screen. */
	private long free(int i) {
		long id = ids[i], free = sent[i];
		if (has(id - 1)) free = Math.max(free, done[at(id - 1)]);
		for (long old = id - 1; old > id - SIZE + 2 && has(old); old--) {
			// An image leaves the screen when the next one comes
			if (image[at(old)] == image[i]) return Math.max(free, shown[at(old + 1)]);
		}
		return free;
	}

	private void judge(int i, long now) {
		// A picture that is late makes the one after it late too, which says nothing about that one
		boolean alone = has(ids[i] - 1) && got[at(ids[i] - 1)] < wanted[i], isLate = alone && got[i] > wanted[i];
		double left = screen.time(wanted[i]) - done[i];
		if (!isLate) deadline.inTime(now, left);
		else if (left > 0) deadline.late(now, left);
		late += ((isLate ? 1 : 0) - late) / 128;
		if (late > (gaps() ? 0.25 : 0.1) || on && between > normal * 1.25) {
			// This doesn't work here, so leave it alone for a while
			late = 0;
			paused = true;
			pausedUntil = now + (long) pause;
			pause = Math.min(pause * 2, 300e9);
		}
	}

	/** Whether some refreshes have no new picture anyway, because of an FPS limit. Then a late one hardly shows. */
	private boolean gaps() {
		return between > screen.step() * 1.1;
	}

	private void decide(long now) {
		double step = screen.step(), most = step * (on ? 0.92 : 0.8);
		// This much delay is worth it to have one late picture less per second
		after.price(step * (gaps() ? 0.5 : 2));
		if (paused && now - pausedUntil > 0) paused = false;
		// Some drivers only tell when a picture is done, and some screens wait for that. Then there is no refresh to aim at.
		boolean can = !paused && screen.known() && game < most && card < most && ahead > (on ? 250_000 : 600_000) && has(lastShown) && id - lastShown < 6;
		if (can && !on) {
			normal = Math.max(between, step);
			// Start with the line as it is and make it shorter slowly, else the camera would jump
			lead = shown[at(lastShown)] - mouse[at(lastShown)];
			early = before.get();
		}
		on = can;
		// If a frame with a tick takes longer than a refresh, the one before it has to be ready earlier
		double overlap = Math.max(0, before.get() + drawing - step);
		lead += Math.clamp(Math.min(after.get() + overlap + deadline.get() + MARGIN, step * 2.5) - lead, -step * 0.03, step * 0.25);
		early += Math.clamp(before.get() - early, -step * 0.03, step * 0.1);
	}

	/** The refresh that shows a picture, or probably will. */
	private long place(long id, long now) {
		long place = got[at(lastShown)], soon = (long) deadline.tooShort();
		for (long next = lastShown + 1; next <= id && has(next); next++) {
			int i = at(next);
			place = Math.max(place + 1, done[i] != 0 ? screen.after(done[i] + soon) : Math.max(wanted[i], screen.after(now + soon)));
		}
		return place;
	}

	private static int at(long id) {
		return (int) (id % SIZE);
	}

	private boolean has(long id) {
		return id > 0 && ids[at(id)] == id;
	}

	@Override
	public synchronized String toString() {
		return String.format("%s, pictures are %.1f ms old, mouse %.1f ms before the refresh, frame %.1f ms before that, deadline %.1f ms, game %.1f ms, card %.1f ms, done %.1f ms ahead, late %.3f, refresh %.3f ms",
				on ? "on" : paused ? "paused" : screen.known() ? "off" : "no rhythm", age / 1e6, lead / 1e6, early / 1e6, deadline.get() / 1e6, game / 1e6, card / 1e6, ahead / 1e6, late, screen.step() / 1e6);
	}
}
