package dev.pneumono.core;

import java.util.Arrays;

/**
 * How much time to set aside for work that takes longer at some times than at others. Enough for all of it would make every picture
 * older because of a single slow one, so this weighs one against the other. Times are in nanoseconds.
 */
public final class Allowance {
	private static final int PARTS = 128;
	/** Work counts less the longer ago it was. After this time a third of it is left. */
	private static final double REMEMBER = 10e9;

	private final double[] weights = new double[PARTS];
	private double part = 1;
	private double weight = 1;
	private long last;
	private int count;
	private double enough;
	private double price;

	/** @param most the longest time that makes sense to set aside */
	public void start(double most, double price) {
		part = most / (PARTS - 1);
		price(price);
		Arrays.fill(weights, 0);
		weight = 1;
		count = 0;
		enough = 0;
	}

	/** @param price how much time it is worth to have one less per second that takes longer */
	public void price(double price) {
		this.price = price;
	}

	public void add(long now, double time) {
		if (count > 0) weight *= Math.exp(Math.clamp(now - last, 0, 1_000_000_000L) / REMEMBER);
		last = now;
		weights[Math.clamp((int) (time / part), 0, PARTS - 1)] += weight;
		if (weight > 1e6) {
			for (int i = 0; i < PARTS; i++) weights[i] /= weight;
			weight = 1;
		}
		if (count++ % 8 == 0 || time > enough) choose();
	}

	private void choose() {
		double perSecond = 0, lowest = Double.MAX_VALUE, each = 1e9 / REMEMBER / weight;
		for (int i = PARTS - 1; i >= 0; i--) {
			// With this much time, all that is in the parts above takes too long
			double set = (i + 1) * part, cost = set + perSecond * price;
			if (cost < lowest) {
				lowest = cost;
				enough = set;
			}
			perSecond += weights[i] * each;
		}
	}

	public double get() {
		return enough;
	}
}
