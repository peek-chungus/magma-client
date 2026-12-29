package dev.pneumono.core;

/**
 * Minecraft places moving things between two ticks using a clock that only counts whole milliseconds, so at high FPS they
 * move by uneven steps. This adds back the part of the millisecond that was cut off. Only drawing uses the result: when
 * ticks happen is still decided by Minecraft's own clock.
 */
public final class SubTick {
	private SubTick() {}

	/** The part of a tick that {@code millis} leaves out of {@code nanos}. */
	public static float lost(long nanos, long millis, float millisPerTick) {
		return Math.clamp(nanos - millis * 1_000_000, 0, 999_999) / 1e6f / millisPerTick;
	}

	/** Never reaches the next tick, because that tick has not run yet. */
	public static float add(float partialTick, float lost) {
		return partialTick >= 1 ? partialTick : Math.min(partialTick + lost, Math.nextDown(1f));
	}
}
