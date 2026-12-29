package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RangeTest {
	private static final class Input extends Range {
		double value;

		void is(double low, double high) {
			set(low, high);
		}

		void isUnclear(double low, double high) {
			set(low, high, true);
		}

		@Override
		public void update() {}
	}

	private record Formula(Range range, DoubleSupplier value) {}

	@Test
	void everyResultIsInTheRange() {
		Random random = new Random(1);
		for (int round = 0; round < 2000; round++) {
			List<Input> inputs = new ArrayList<>();
			Formula formula = formula(random, 4, inputs);
			for (int setting = 0; setting < 5; setting++) {
				for (Input input : inputs) {
					double one = random.nextGaussian() * 2, other = one + random.nextDouble() * (random.nextBoolean() ? 0.1 : 3);
					if (random.nextInt(8) == 0) input.isUnclear(one, other);
					else input.is(one, other);
				}
				formula.range.update();
				for (int sample = 0; sample < 40; sample++) {
					for (Input input : inputs) {
						if (input.maybeNaN() && random.nextInt(3) == 0) input.value = Double.NaN;
						else input.value = input.low() + (input.high() - input.low()) * (random.nextInt(3) == 0 ? random.nextInt(2) : random.nextDouble());
					}
					double value = formula.value.getAsDouble();
					if (Double.isNaN(value)) assertTrue(formula.range.maybeNaN());
					else assertTrue(value >= formula.range.low() - 1e-9 && value <= formula.range.high() + 1e-9, () -> value + " is not between " + formula.range.low() + " and " + formula.range.high());
				}
			}
		}
	}

	private static Formula formula(Random random, int depth, List<Input> inputs) {
		if (depth == 0 || random.nextInt(6) == 0) {
			if (random.nextInt(4) == 0) {
				double value = random.nextGaussian();
				return new Formula(Range.of(value), () -> value);
			}
			Input input = new Input();
			inputs.add(input);
			return new Formula(input, () -> input.value);
		}
		Formula a = formula(random, depth - 1, inputs), b = formula(random, depth - 1, inputs);
		return switch (random.nextInt(11)) {
			case 0 -> new Formula(Range.sum(a.range, b.range), () -> a.value.getAsDouble() + b.value.getAsDouble());
			case 1 -> new Formula(Range.product(a.range, b.range), () -> a.value.getAsDouble() * b.value.getAsDouble());
			case 2 -> new Formula(Range.min(a.range, b.range), () -> Math.min(a.value.getAsDouble(), b.value.getAsDouble()));
			case 3 -> new Formula(Range.max(a.range, b.range), () -> Math.max(a.value.getAsDouble(), b.value.getAsDouble()));
			case 4 -> new Formula(Range.absolute(a.range), () -> Math.abs(a.value.getAsDouble()));
			case 5 -> new Formula(Range.rising(a.range, Math::tanh), () -> Math.tanh(a.value.getAsDouble()));
			case 6 -> new Formula(Range.difference(a.range, b.range), () -> a.value.getAsDouble() - b.value.getAsDouble());
			// 26.4.1 only takes the second number if it is lower or higher than the first one, and NaN never is
			case 8 -> new Formula(Range.min(a.range, b.range), () -> {
				double first = a.value.getAsDouble(), second = b.value.getAsDouble();
				return second < first ? second : first;
			});
			case 9 -> new Formula(Range.max(a.range, b.range), () -> {
				double first = a.value.getAsDouble(), second = b.value.getAsDouble();
				return second > first ? second : first;
			});
			case 7 -> {
				Formula c = formula(random, depth - 1, inputs);
				yield new Formula(Range.mix(a.range, b.range, c.range), () -> b.value.getAsDouble() + a.value.getAsDouble() * (c.value.getAsDouble() - b.value.getAsDouble()));
			}
			default -> {
				Formula c = formula(random, depth - 1, inputs);
				yield new Formula(Range.choice(a.range, -0.5, 0.5, b.range, c.range), () -> {
					double number = a.value.getAsDouble();
					return number >= -0.5 && number < 0.5 ? b.value.getAsDouble() : c.value.getAsDouble();
				});
			}
		};
	}

	@Test
	void aChoiceThatIsClearKnowsMore() {
		Input number = new Input();
		Range choice = Range.choice(number, 0, 1, Range.of(5), Range.of(-5));
		number.is(0, 0.9);
		choice.update();
		assertEquals(5, choice.low(), 0.001);
		number.is(1.1, 2);
		choice.update();
		assertEquals(-5, choice.high(), 0.001);
		number.is(0.5, 1);
		choice.update();
		assertEquals(-5, choice.low(), 0.001);
		assertEquals(5, choice.high(), 0.001);
	}

	@Test
	void aMixStaysBetweenBothNumbers() {
		Input part = new Input();
		Range mix = Range.mix(part, Range.of(-1), Range.between(2, 3));
		part.is(0, 1);
		mix.update();
		assertEquals(-1, mix.low(), 0.001);
		assertEquals(3, mix.high(), 0.001);
		part.is(0.5, 0.5);
		mix.update();
		assertEquals(0.5, mix.low(), 0.001);
		assertEquals(1, mix.high(), 0.001);
	}

	/** The game uses floats in 26.4.1, and they lose a bit in every step. */
	@Test
	void roundingStaysInTheRange() {
		Random random = new Random(2);
		for (int round = 0; round < 100_000; round++) {
			float part = random.nextFloat(), first = (float) random.nextGaussian() * 1000, second = first + (float) random.nextGaussian();
			Range mix = Range.mix(Range.of(part), Range.of(first), Range.of(second)), sum = Range.sum(Range.of(first), Range.of(part)), product = Range.product(Range.of(first), Range.of(second));
			mix.update();
			sum.update();
			product.update();
			assertIn(mix, first + part * (second - first));
			assertIn(sum, first + part);
			assertIn(product, first * second);
		}
	}

	@Test
	void nothingIsClearWithoutANumber() {
		Input unclear = new Input();
		unclear.isUnclear(3, 4);
		assertFalse(unclear.isAbove(2));
		assertTrue(unclear.isNeverAbove(5));
		Range higher = Range.max(Range.of(1), unclear);
		higher.update();
		assertFalse(higher.isAbove(0));
		Range choice = Range.choice(unclear, 2, 5, Range.of(1), Range.of(-1));
		choice.update();
		assertFalse(choice.maybeNaN());
		assertEquals(-1, choice.low(), 0.001);
		assertEquals(1, choice.high(), 0.001);
		assertFalse(Range.unknown().isNeverAbove(1e30));
	}

	private static void assertIn(Range range, float value) {
		assertTrue(value >= range.low() && value <= range.high(), () -> value + " is not between " + range.low() + " and " + range.high());
	}

	@Test
	void whatIsNotKnownStaysUnknown() {
		Range range = Range.product(Range.of(0), new Input());
		range.update();
		assertTrue(range.maybeNaN());
		assertEquals(Double.NEGATIVE_INFINITY, range.low());
		assertEquals(Double.POSITIVE_INFINITY, range.high());
		Range sum = Range.min(Range.sum(Range.of(1), new Input()), Range.of(3));
		sum.update();
		assertEquals(Double.NEGATIVE_INFINITY, sum.low());
		assertEquals(3, sum.high(), 0.001);
	}
}
