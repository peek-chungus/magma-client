package dev.pneumono.test;

/** Stands for a mod that adds something to the HUD from outside of the game's HUD, so its hook runs in every frame. */
public final class LateHud {
	/** Right before the game works out its HUD, like Ping Wheel, or right before everything is drawn. */
	public enum Place {BEFORE_HUD, BEFORE_DRAWING}

	/** Null while the mod adds nothing. */
	public static volatile Place place;
	/** See-through, so that drawing it twice looks different. */
	public static final int COLOR = 0x80FF00FF;

	private LateHud() {}
}
