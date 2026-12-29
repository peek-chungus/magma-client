package dev.pneumono.test;

import net.minecraft.client.Minecraft;

/** Only 26.4.1 stops after each step of a frame. VulkanMod doesn't. */
final class Steps {
	static final int OUTLINE = 0;

	private Steps() {}

	static boolean here() {
		return false;
	}

	static void on(boolean on) {}

	static int stops() {
		return 0;
	}

	static void still(Minecraft mc, boolean still) {}

	static String[] options() {
		return new String[0];
	}

	static void set(Minecraft mc, String option, boolean on) {}
}
