package small;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.Arrays;
import java.util.Locale;

/** What a frame costs. The client and the Rust program measure themselves the same way. */
final class Meter {
	/**
	 * Where the time of the main thread goes: waiting until the card is done with an older frame, asking the screen for a picture to draw into,
	 * finding what is in view, listing what the card has to draw, telling the driver what to do, and handing over.
	 */
	static final int EVENTS = 0, WAIT = 1, ACQUIRE = 2, SEARCH = 3, LIST = 4, RECORD = 5, SUBMIT = 6, PRESENT = 7;
	private static final String[] NAMES = {"events", "wait", "acquire", "search", "list", "record", "submit", "present"};
	private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
	private static final com.sun.management.OperatingSystemMXBean SYSTEM = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();

	private long[] frames = new long[1 << 16];
	private int count, active, cardFrames;
	private final long[] spent = new long[NAMES.length];
	private double card, cardWaits;
	private long began, mainCpu, allCpu;

	void start() {
		count = active = cardFrames = 0;
		card = cardWaits = 0;
		Arrays.fill(spent, 0);
		mainCpu = THREADS.getCurrentThreadCpuTime();
		allCpu = SYSTEM.getProcessCpuTime();
		began = System.nanoTime();
	}

	/** Adds the time since then, and gives back the time now. */
	long add(int part, long since) {
		long now = System.nanoTime();
		spent[part] += now - since;
		return now;
	}

	void card(double works, double waits) {
		card += works;
		cardWaits += waits;
		cardFrames++;
	}

	void frame(long nanos, boolean windowActive) {
		if (count == frames.length) frames = Arrays.copyOf(frames, count * 2);
		frames[count++] = nanos;
		if (windowActive) active++;
	}

	double seconds() {
		return (System.nanoTime() - began) / 1e9;
	}

	/** All times are in millionths of a second per frame. */
	String stop() {
		double all = System.nanoTime() - began;
		long main = THREADS.getCurrentThreadCpuTime() - mainCpu, process = SYSTEM.getProcessCpuTime() - allCpu;
		long[] sorted = Arrays.copyOf(frames, count);
		Arrays.sort(sorted);
		int slowest = Math.max(count / 100, 1);
		long slow = 0;
		for (int i = count - slowest; i < count; i++) slow += sorted[i];
		StringBuilder json = new StringBuilder();
		put(json, "frames", count);
		put(json, "fps", count / (all / 1e9));
		put(json, "onePercentLowFps", slowest / (slow / 1e9));
		put(json, "frame", all / 1e3 / count);
		put(json, "work", (all - spent[WAIT] - spent[ACQUIRE]) / 1e3 / count);
		for (int i = 0; i < NAMES.length; i++) put(json, NAMES[i], spent[i] / 1e3 / count);
		put(json, "mainCpu", main / 1e3 / count);
		put(json, "allCpu", process / 1e3 / count);
		if (cardFrames > 0) {
			put(json, "card", card / 1e3 / cardFrames);
			put(json, "cardWaits", cardWaits / 1e3 / cardFrames);
		}
		put(json, "windowActivePercent", 100.0 * active / count);
		return json.toString();
	}

	private static void put(StringBuilder json, String name, double value) {
		json.append(String.format(Locale.ROOT, "\"%s\": %.4f, ", name, value));
	}
}
