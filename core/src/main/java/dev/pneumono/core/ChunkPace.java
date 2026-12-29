package dev.pneumono.core;

/**
 * How many chunks may load for a player at the same time. The game allows 4 on every computer, so most of a modern processor waits
 * while the land around the player fills in. Close to the player it stays near the game's number: those chunks are needed first,
 * and with too many others at the same time they would come later.
 */
public final class ChunkPace {
	/** With more than this the land isn't there any sooner, because its last steps only run for one chunk at a time. */
	private static final int MOST = 16;
	private static final int MORE_PER_CHUNK_AWAY = 4;

	private ChunkPace() {}

	/** The distance is that of the nearest chunk that is still waiting, counted in chunks. */
	public static int atOnce(int game, int distance) {
		return Math.max(game, Math.min(MOST, game + MORE_PER_CHUNK_AWAY * distance));
	}
}
