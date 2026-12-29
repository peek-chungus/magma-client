package dev.pneumono.core;

/** Frame-rate independent easing, used for zoom. */
public final class Smooth {
	private double value;
	private long last;

	public Smooth(double start) {
		value = start;
	}

	/** Moves toward target, covering most of the distance in {@code seconds}. Zero seconds jumps straight there. */
	public double update(double target, double seconds, long nowNanos) {
		double dt = last == 0 ? 0 : (nowNanos - last) / 1e9;
		last = nowNanos;
		value = seconds <= 0 ? target : target + (value - target) * Math.exp(-4 * dt / seconds);
		if (Math.abs(value - target) < 1e-3) value = target;
		return value;
	}

	public double value() {
		return value;
	}
}
