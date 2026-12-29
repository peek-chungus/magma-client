package dev.pneumono.core;

/** How much of the last frame motion blur keeps. */
public final class BlurMath {
	/** After a longer gap the last frame shows somewhere else, so none of it is kept. */
	private static final double LONGEST_GAP = 0.25;

	private BlurMath() {}

	/** Strength is what is kept at 60 FPS. Any other frame rate gets the share that makes the blur last just as long. */
	public static float keep(double strength, double seconds) {
		if (!(seconds > 0) || seconds > LONGEST_GAP) return 0;
		return (float) Math.pow(Math.clamp(strength, 0.0, 0.95), seconds * 60);
	}
}
