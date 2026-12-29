package dev.pneumono.core;

import java.util.Arrays;

/**
 * The 1% low of the last seconds, for the FPS box: the average FPS over the slowest 1% of frames. It covers seconds and not
 * a number of frames, because 1000 frames last only a moment on a fast PC, and the number would never stand still.
 * Recording is a few additions, because it runs every frame.
 */
public final class RecentLow {
	private static final int SECONDS = 5;
	private static final long SECOND = 1_000_000_000L;
	/** Frames of almost the same length share a bucket: 16 for each doubling of the time. */
	private static final int BUCKETS = 60 * 16;

	private final int[][] counts = new int[SECONDS][BUCKETS];
	private final long[][] nanos = new long[SECONDS][BUCKETS];
	private int second;
	private long secondStart;
	private boolean empty = true;
	private double low;

	/** Adds a frame that ended now. The answer changes when a second is over. */
	public void record(long now, long frameNanos) {
		if (frameNanos <= 0) return;
		if (empty) secondStart = now - frameNanos;
		empty = false;
		int bucket = bucket(frameNanos);
		counts[second][bucket]++;
		nanos[second][bucket] += frameNanos;
		if (now - secondStart < SECOND) return;
		low = summarize();
		second = (second + 1) % SECONDS;
		Arrays.fill(counts[second], 0);
		Arrays.fill(nanos[second], 0);
		secondStart = now;
	}

	/** In frames per second, or 0 before the first second is over. */
	public double get() {
		return low;
	}

	public void clear() {
		if (empty) return;
		for (int i = 0; i < SECONDS; i++) {
			Arrays.fill(counts[i], 0);
			Arrays.fill(nanos[i], 0);
		}
		empty = true;
		low = 0;
	}

	private static int bucket(long frameNanos) {
		int shift = Math.max(0, 59 - Long.numberOfLeadingZeros(frameNanos));
		return shift * 16 + (int) (frameNanos >>> shift);
	}

	private double summarize() {
		int frames = 0;
		for (int[] c : counts) for (int n : c) frames += n;
		int slow = Math.max(1, frames / 100);
		int left = slow;
		double total = 0;
		for (int b = BUCKETS - 1; left > 0; b--) {
			int here = 0;
			long time = 0;
			for (int s = 0; s < SECONDS; s++) {
				here += counts[s][b];
				time += nanos[s][b];
			}
			if (here == 0) continue;
			int taken = Math.min(left, here);
			total += (double) time * taken / here;
			left -= taken;
		}
		return slow * (double) SECOND / total;
	}
}
