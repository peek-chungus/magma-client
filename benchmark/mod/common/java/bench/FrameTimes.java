package bench;

import com.google.gson.JsonObject;
import java.util.Arrays;

/** Every frame time of one phase, in nanoseconds. */
final class FrameTimes {
	/** One frame at 60 FPS. Shorter frames are never counted as stutters, because nobody can see them. */
	private static final double NOTICEABLE_MS = 1000 / 60.0;

	private long[] times = new long[1 << 16];
	private int count;

	void add(long nanos) {
		if (count == times.length) times = Arrays.copyOf(times, count * 2);
		times[count++] = nanos;
	}

	JsonObject summary() {
		long[] sorted = Arrays.copyOf(times, count);
		Arrays.sort(sorted);
		long total = 0;
		for (long time : sorted) total += time;
		double median = sorted[count / 2] / 1e6;
		int slowest = Math.max(1, count / 100);
		long slowTotal = 0;
		for (int i = count - slowest; i < count; i++) slowTotal += sorted[i];
		int stutters = 0;
		for (long time : sorted) if (time / 1e6 > Math.max(NOTICEABLE_MS, median * 2.5)) stutters++;

		JsonObject json = new JsonObject();
		json.addProperty("frames", count);
		json.addProperty("averageFps", count / (total / 1e9));
		json.addProperty("onePercentLowFps", slowest / (slowTotal / 1e9));
		json.addProperty("medianFrameMs", median);
		json.addProperty("slowestFrameMs", sorted[count - 1] / 1e6);
		json.addProperty("stuttersPerMinute", stutters / (total / 6e10));
		return json;
	}
}
