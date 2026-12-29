package dev.pneumono.test;

import net.minecraft.client.Minecraft;

/** Pretends that the window has or lost focus. */
final class Focus {
	private Focus() {}

	static void set(Minecraft minecraft, boolean focused) {
		minecraft.setWindowActive(focused);
	}
}
