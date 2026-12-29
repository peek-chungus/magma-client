package dev.pneumono.test;

import net.minecraft.client.Minecraft;

/** Pretends that the window has or lost focus. */
final class Focus {
	private Focus() {}

	static void set(Minecraft minecraft, boolean focused) {
		try {
			var field = minecraft.getWindow().getClass().getDeclaredField("focused");
			field.setAccessible(true);
			field.set(minecraft.getWindow(), focused);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
