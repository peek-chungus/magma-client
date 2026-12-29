package dev.pneumono.test;

import net.minecraft.client.Minecraft;

/** Only 1.21.11 has its own way to draw the boxes of mobs. Sodium is about as fast on 26.4.1. */
final class Boxes {
	private Boxes() {}

	static void check(Minecraft mc) {}

	/** How many sides of boxes were left out so far, or -1 without that. */
	static int skipped() {
		return -1;
	}

	/** The game itself draws armor and its glint at once. */
	static int glints() {
		return -1;
	}
}
