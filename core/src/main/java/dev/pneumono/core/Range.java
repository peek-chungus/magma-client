package dev.pneumono.core;

import java.util.function.DoubleUnaryOperator;

/**
 * The lowest and the highest number that something can be. Ranges are put together the way a formula is. With the ranges of what
 * goes into the formula, that tells what can come out of it, without trying all the numbers in between.
 *
 * <p>What comes out may also be NaN, something that is not a number. Far out in the End, 1.21.11 takes the root of a negative number, for
 * example, and where numbers have no limit, there may be infinity minus infinity. Whatever is made of NaN is not a number either, except
 * where a formula only compares it.
 */
public abstract class Range {
	/** Computers round, and that can lead a tiny bit out of the range. This is far more than what a float loses in one step of a formula. */
	private static final double ROUNDING = 1e-6;
	private double low = Double.NEGATIVE_INFINITY;
	private double high = Double.POSITIVE_INFINITY;
	private boolean maybeNaN = true;

	public final double low() {
		return low;
	}

	public final double high() {
		return high;
	}

	public final boolean maybeNaN() {
		return maybeNaN;
	}

	/** Is it a number above the limit, whatever happens? */
	public final boolean isAbove(double limit) {
		return low > limit && !maybeNaN;
	}

	/** Can it never be a number above the limit? */
	public final boolean isNeverAbove(double limit) {
		return high <= limit;
	}

	/** Works it out again from the ranges that it is made of. */
	public abstract void update();

	protected final void set(double low, double high, boolean maybeNaN) {
		// Zero times infinity, for example. Then nothing is known.
		if (Double.isNaN(low) || Double.isNaN(high)) {
			this.low = Double.NEGATIVE_INFINITY;
			this.high = Double.POSITIVE_INFINITY;
			this.maybeNaN = true;
			return;
		}
		this.low = low == Double.POSITIVE_INFINITY ? low : low - Math.abs(low) * ROUNDING;
		this.high = high == Double.NEGATIVE_INFINITY ? high : high + Math.abs(high) * ROUNDING;
		this.maybeNaN = maybeNaN || Double.isInfinite(low) || Double.isInfinite(high);
	}

	/** For numbers that are known. */
	protected final void set(double low, double high) {
		set(low, high, false);
	}

	public static Range unknown() {
		return between(Double.NaN, Double.NaN, true);
	}

	public static Range of(double value) {
		return between(value, value);
	}

	public static Range between(double low, double high) {
		return between(low, high, false);
	}

	public static Range between(double low, double high, boolean maybeNaN) {
		Range range = new Range() {
			@Override
			public void update() {}
		};
		range.set(low, high, maybeNaN);
		return range;
	}

	public static Range sum(Range a, Range b) {
		return new Range() {
			@Override
			public void update() {
				a.update();
				b.update();
				set(a.low + b.low, a.high + b.high, a.maybeNaN || b.maybeNaN);
			}
		};
	}

	public static Range difference(Range a, Range b) {
		return new Range() {
			@Override
			public void update() {
				a.update();
				b.update();
				set(a.low - b.high, a.high - b.low, a.maybeNaN || b.maybeNaN);
			}
		};
	}

	public static Range product(Range a, Range b) {
		return new Range() {
			@Override
			public void update() {
				a.update();
				b.update();
				double one = a.low * b.low, two = a.low * b.high, three = a.high * b.low, four = a.high * b.high;
				set(Math.min(Math.min(one, two), Math.min(three, four)), Math.max(Math.max(one, two), Math.max(three, four)), a.maybeNaN || b.maybeNaN);
			}
		};
	}

	/** The lower one of two numbers. */
	public static Range min(Range a, Range b) {
		return new Range() {
			@Override
			public void update() {
				a.update();
				b.update();
				double high = Math.min(a.high, b.high);
				// Next to NaN, 26.4.1 may take the other number as it is
				if (a.maybeNaN) high = Math.max(high, b.high);
				if (b.maybeNaN) high = Math.max(high, a.high);
				set(Math.min(a.low, b.low), high, a.maybeNaN || b.maybeNaN);
			}
		};
	}

	/** The higher one of two numbers. */
	public static Range max(Range a, Range b) {
		return new Range() {
			@Override
			public void update() {
				a.update();
				b.update();
				double low = Math.max(a.low, b.low);
				if (a.maybeNaN) low = Math.min(low, b.low);
				if (b.maybeNaN) low = Math.min(low, a.low);
				set(low, Math.max(a.high, b.high), a.maybeNaN || b.maybeNaN);
			}
		};
	}

	public static Range absolute(Range of) {
		return new Range() {
			@Override
			public void update() {
				of.update();
				double one = Math.abs(of.low), other = Math.abs(of.high);
				set(of.low <= 0 && of.high >= 0 ? 0 : Math.min(one, other), Math.max(one, other), of.maybeNaN);
			}
		};
	}

	/** The first one at 0, the second one at 1, and in between a mix of both. */
	public static Range mix(Range part, Range first, Range second) {
		return new Range() {
			@Override
			public void update() {
				part.update();
				first.update();
				second.update();
				double from = part.low, to = part.high, rounding = (size(first) + size(second)) * ROUNDING;
				set(Math.min(low(1 - from, first) + low(from, second), low(1 - to, first) + low(to, second)) - rounding,
						Math.max(high(1 - from, first) + high(from, second), high(1 - to, first) + high(to, second)) + rounding, part.maybeNaN || first.maybeNaN || second.maybeNaN);
			}

			private static double low(double times, Range range) {
				return Math.min(times * range.low, times * range.high);
			}

			private static double high(double times, Range range) {
				return Math.max(times * range.low, times * range.high);
			}

			private static double size(Range range) {
				return Math.max(Math.abs(range.low), Math.abs(range.high));
			}
		};
	}

	/** The function must never give less for a higher number. */
	public static Range rising(Range of, DoubleUnaryOperator function) {
		return new Range() {
			@Override
			public void update() {
				of.update();
				set(function.applyAsDouble(of.low), function.applyAsDouble(of.high), of.maybeNaN);
			}
		};
	}

	/** One of two things, depending on whether a number is at least "from" and lower than "to". NaN is not. */
	public static Range choice(Range number, double from, double to, Range inside, Range outside) {
		return new Range() {
			@Override
			public void update() {
				number.update();
				boolean canBeInside = number.high >= from && number.low < to;
				boolean canBeOutside = number.maybeNaN || number.low < from || number.high >= to;
				double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY;
				boolean maybeNaN = false;
				if (canBeInside) {
					inside.update();
					low = inside.low;
					high = inside.high;
					maybeNaN = inside.maybeNaN;
				}
				if (canBeOutside) {
					outside.update();
					low = Math.min(low, outside.low);
					high = Math.max(high, outside.high);
					maybeNaN |= outside.maybeNaN;
				}
				set(low, high, maybeNaN);
			}
		};
	}
}
