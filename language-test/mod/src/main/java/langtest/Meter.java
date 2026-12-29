package langtest;

import com.google.gson.JsonObject;

import java.lang.management.ManagementFactory;
import java.util.Arrays;

/** What a frame costs in the client. The small programs measure themselves the same way. Render thread only. */
public final class Meter {
	/** Where the main thread's time goes: two waits for the card, two calls that are the driver's work, and two parts of drawing the land. */
	public static final int WAIT = 0, ACQUIRE = 1, SUBMIT = 2, PRESENT = 3, SEARCH = 4, LAND = 5;
	private static final String[] NAMES = {"wait", "acquire", "submit", "present", "search", "land"};
	private static final long[] SPENT = new long[NAMES.length];

	private long[] frames = new long[1 << 16];
	private int count, active;
	private long began, mainCpu, processCpu;

	public static void add(int kind, long since) {
		SPENT[kind] += System.nanoTime() - since;
	}

	void start() {
		count = active = 0;
		Arrays.fill(SPENT, 0);
		CardClock.restart();
		mainCpu = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
		processCpu = processCpu();
		began = System.nanoTime();
	}

	void frame(long nanos, boolean windowActive) {
		if (count == frames.length) frames = Arrays.copyOf(frames, count * 2);
		frames[count++] = nanos;
		if (windowActive) active++;
	}

	double seconds() {
		return (System.nanoTime() - began) / 1e9;
	}

	JsonObject stop() {
		double all = System.nanoTime() - began;
		long main = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - mainCpu, process = processCpu() - processCpu;
		long[] sorted = Arrays.copyOf(frames, count);
		Arrays.sort(sorted);
		int slowest = Math.max(1, count / 100);
		long slow = 0;
		for (int i = count - slowest; i < count; i++) slow += sorted[i];
		JsonObject json = new JsonObject();
		json.addProperty("frames", count);
		json.addProperty("fps", count / (all / 1e9));
		json.addProperty("onePercentLowFps", slowest / (slow / 1e9));
		json.addProperty("frame", all / 1e3 / count);
		double work = all - SPENT[WAIT] - SPENT[ACQUIRE];
		json.addProperty("work", work / 1e3 / count);
		for (int i = 0; i < NAMES.length; i++) json.addProperty(NAMES[i], SPENT[i] / 1e3 / count);
		json.addProperty("mainCpu", main / 1e3 / count);
		json.addProperty("allCpu", process / 1e3 / count);
		CardClock.report(json);
		json.addProperty("windowActivePercent", 100.0 * active / count);
		return json;
	}

	private static long processCpu() {
		return ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean system ? system.getProcessCpuTime() : 0;
	}
}
