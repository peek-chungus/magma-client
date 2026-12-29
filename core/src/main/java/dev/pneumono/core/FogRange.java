package dev.pneumono.core;

/** Works out where custom fog starts and ends, in blocks. Fog is clear before its start and solid after its end. */
public final class FogRange {
	private FogRange() {}

	/**
	 * @param normalEnd where the game's own fog ends
	 * @param view the render distance
	 * @param percent wanted distance, as a percentage of how far the player can normally see
	 * @param thinner whether the fog may end farther away than the game's own
	 */
	public static float end(float normalEnd, float view, double percent, boolean thinner) {
		float end = (float) (Math.min(normalEnd, view) * percent / 100);
		return thinner ? end : Math.min(end, normalEnd);
	}

	/** Without thinner fog, the start stays where the game's own fog is at most 10% solid. */
	public static float start(float normalStart, float normalEnd, float end, double percent, boolean thinner) {
		float start = (float) (end * percent / 100);
		return thinner ? start : Math.min(start, Math.max(0, normalStart + 0.1f * (normalEnd - normalStart)));
	}
}
