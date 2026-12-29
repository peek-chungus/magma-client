package dev.pneumono.core;

/**
 * Learns when a screen shows a new picture, from messages about when it did. Screens do that in even steps. The messages come from a
 * thread that has to wake up first, so they are a little late, and sometimes more than a little, but never early. Times are in nanoseconds.
 */
public final class Refreshes {
	private static final int SIZE = 64;

	/** The last pictures: when they came up, after the first one, and the number of that refresh. */
	private final double[] times = new double[SIZE];
	private final long[] numbers = new long[SIZE];
	private int count;
	private long base;
	private double first;
	private double stated;
	private double tolerance;
	private double step;
	private double even;
	private long lastNumber;
	private long lastTime;

	/** @param step the time between two refreshes that the monitor states. Some leave out the fraction, so 59 can be 59.94 per second. */
	public void start(double step) {
		stated = this.step = step;
		tolerance = Math.min(0.025, step / 1e9 + 0.002);
		lastNumber = 0;
		forget();
	}

	private void forget() {
		count = 0;
		even = 0;
	}

	/** Whether the pictures come in even steps. They don't without VSync, or on a screen that waits for the next picture (like G-Sync). */
	public boolean known() {
		return count >= SIZE && even > 0.8;
	}

	public double step() {
		return step;
	}

	/** When a refresh is. */
	public long time(long number) {
		return base + (long) (first + number * step);
	}

	/** The first refresh at or after a time. */
	public long after(long time) {
		return (long) Math.ceil((time - base - first) / step);
	}

	/** The refresh of an earlier picture. A later message can show that the message about it was late. @param ago 0 for the last one */
	public long number(int ago) {
		return numbers[(count - 1 - ago) & SIZE - 1];
	}

	/** Whether that many pictures are known. */
	public boolean has(int pictures) {
		return count >= pictures;
	}

	/** A new picture came up. Returns the number of that refresh. */
	public long shown(long time) {
		if (count > 0 && time - base - times[count - 1 & SIZE - 1] > step * 1000) forget();
		if (count == 0) {
			// Numbers always go up, also after starting over, because somebody may still use the last ones
			long next = lastNumber == 0 ? 1 : lastNumber + Math.max(1, Math.round((time - lastTime) / step));
			base = time;
			first = -next * step;
		}
		double now = time - base;
		long number = (long) Math.floor((now - first) / step + 0.15);
		if (count > 0) {
			double since = now - times[count - 1 & SIZE - 1], off = Math.abs(since - Math.max(1, Math.rint(since / step)) * step);
			even += ((off < step * 0.12 + 200_000 ? 1 : 0) - even) / 24;
			if (number <= number(0)) number = makeRoom(number);
		}
		times[count & SIZE - 1] = now;
		numbers[count & SIZE - 1] = lastNumber = number;
		lastTime = time;
		count++;
		fit();
		return number;
	}

	/** Two pictures never share a refresh, so if this one's is taken, the messages about the ones before it were a whole refresh late. */
	private long makeRoom(long number) {
		int known = Math.min(count, SIZE);
		for (int late = 1; late <= 8 && late <= known; late++) {
			if (late < known && number(late) >= number - late) continue;
			for (int i = 0; i < late; i++) numbers[count - 1 - i & SIZE - 1] = number - 1 - i;
			return number;
		}
		return number(0) + 1;
	}

	/** The messages that were the least late are right, so a line below all of them says when the refreshes are. */
	private void fit() {
		int known = Math.min(count, SIZE);
		if (known >= 8) {
			int older = lowest(known / 2, known), newer = lowest(0, known / 2);
			double drift = above(newer) - above(older);
			if (Math.abs(drift) > step * 0.15 + 100_000) {
				// These are not the steps of this screen. Maybe it waits for each picture, and an FPS limit makes those come almost as fast
				forget();
				return;
			}
			step = Math.clamp(step + drift / (number(newer) - number(older)) * (count < SIZE * 2 ? 0.3 : 0.05), stated * (1 - tolerance), stated * (1 + tolerance));
		}
		first = above(lowest(0, known));
	}

	private double above(int ago) {
		int i = count - 1 - ago & SIZE - 1;
		return times[i] - numbers[i] * step;
	}

	private int lowest(int from, int to) {
		int lowest = from;
		for (int i = from + 1; i < to; i++) {
			if (above(i) < above(lowest)) lowest = i;
		}
		return lowest;
	}
}
