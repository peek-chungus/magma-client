package dev.pneumono.core;

import java.util.Arrays;

/** Ring buffer of frame times. Recording is allocation free because it runs every frame. */
public final class FrameStats {
	public record Summary(int frames, double averageFps, double onePercentLow, double worstFrameMs) {
		public static final Summary EMPTY = new Summary(0, 0, 0, 0);
	}

	private final long[] nanos;
	private final long[] scratch;
	private int next;
	private int count;

	public FrameStats(int capacity) {
		if (capacity < 1) throw new IllegalArgumentException("capacity");
		nanos = new long[capacity];
		scratch = new long[capacity];
	}

	public void record(long frameNanos) {
		if (frameNanos <= 0) return;
		nanos[next] = frameNanos;
		next = (next + 1) % nanos.length;
		if (count < nanos.length) count++;
	}

	public void clear() {
		next = 0;
		count = 0;
	}

	public int count() {
		return count;
	}

	/** 1% low is the average FPS over the slowest 1% of frames (at least one frame). */
	public Summary summarize() {
		if (count == 0) return Summary.EMPTY;
		System.arraycopy(nanos, 0, scratch, 0, count);
		Arrays.sort(scratch, 0, count);
		long total = 0;
		for (int i = 0; i < count; i++) total += scratch[i];
		int slow = Math.max(1, count / 100);
		long slowTotal = 0;
		for (int i = count - slow; i < count; i++) slowTotal += scratch[i];
		return new Summary(count, count * 1e9 / total, slow * 1e9 / slowTotal, scratch[count - 1] / 1e6);
	}
}
