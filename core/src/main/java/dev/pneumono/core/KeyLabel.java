package dev.pneumono.core;

/** Short names for keys, for the small boxes of the keystrokes HUD. */
public final class KeyLabel {
	private KeyLabel() {}

	/** Takes the key's id, such as "key.keyboard.left", and its name in the player's language. */
	public static String of(String id, String name) {
		switch (id) {
			case "key.keyboard.up": return "\u2191";
			case "key.keyboard.down": return "\u2193";
			case "key.keyboard.left": return "\u2190";
			case "key.keyboard.right": return "\u2192";
			default: break;
		}
		String[] words = name.strip().split("\\s+");
		if (words.length < 2) return name.strip();
		StringBuilder out = new StringBuilder();
		// "Left Shift" is LS and "Button 10" is B10, not another button's B1.
		for (String word : words) {
			if (word.chars().allMatch(Character::isDigit)) out.append(word);
			else out.appendCodePoint(word.codePointAt(0));
		}
		return out.toString();
	}
}
