package dev.pneumono.test;

/** Stands for a mod that adds something to the HUD after the game has worked it out. */
public final class LateHud {
	public static boolean on;
	/** See-through, so that drawing it twice looks different. */
	public static final int COLOR = 0x80FF00FF;

	private LateHud() {}
}
