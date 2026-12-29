package dev.pneumono.core;

/** Counts clicks in the last second. It only observes clicks; it never creates them. */
public final class ClickCounter {
	private static final long WINDOW = 1_000_000_000L;
	private final long[] times = new long[128];
	private int head;
	private int size;

	public void click(long now) {
		if (size == times.length) {
			head = (head + 1) % times.length;
			size--;
		}
		times[(head + size++) % times.length] = now;
	}

	public int perSecond(long now) {
		while (size > 0 && now - times[head] >= WINDOW) {
			head = (head + 1) % times.length;
			size--;
		}
		return size;
	}
}
