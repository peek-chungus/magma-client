package dev.pneumono.test;

/** What the pretend mod in {@code othermod} makes of the game's numbers. Zero leaves a number as it is. */
public final class OtherMod {
	public static volatile float fade;
	public static volatile int chatLines;
	public static volatile long closeDelay;
	/** The delay that the last loading screen really got. */
	public static volatile long usedDelay;

	private OtherMod() {}
}
