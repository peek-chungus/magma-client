package dev.pneumono.client;

/**
 * The game darkens the edge of the screen, more in dark places and not at all in daylight. But it still draws that picture then, over the
 * whole screen and in a color that changes nothing.
 */
public final class DarkEdge {
	/** How often it was left out, for the tests. */
	public static int skipped;

	private DarkEdge() {}

	/** Whether anybody can see the edge in this color. A resource pack may use the colors for something else. */
	public static boolean visible(int color) {
		if ((color & 0xFFFFFF) != 0 || !Modules.FAST_DRAWING.on() || PackShaders.replacedOnScreen()) return true;
		skipped++;
		return false;
	}
}
