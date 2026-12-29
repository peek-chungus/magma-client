package dev.pneumono.core;

/** Which texts read from left to right, whatever the player's language. */
public final class LeftToRight {
	private LeftToRight() {}

	/**
	 * True for a text without Hebrew, Arabic or similar letters. In a language that is written from right to left, the game turns
	 * a text without any letters around, so the coordinates "-20 64 10" would read "10 64 20-". Texts with color codes and other
	 * scripts are left to the game.
	 */
	public static boolean is(String text) {
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			// Hebrew is the first alphabet from right to left.
			if (c >= '\u0590' || c == '\u00a7') return false;
		}
		return true;
	}
}
