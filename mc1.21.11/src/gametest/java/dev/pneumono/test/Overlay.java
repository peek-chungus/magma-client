package dev.pneumono.test;

import net.minecraft.client.Minecraft;

/** What the game draws over the world. Named differently between Minecraft versions. */
final class Overlay {
	private Overlay() {}

	/** Whether F1 hid everything. */
	static boolean hidden(Minecraft minecraft) {
		return minecraft.options.hideGui;
	}

	/** Popups and chat. */
	static void clearPopups(Minecraft minecraft) {
		minecraft.getToastManager().clear();
		minecraft.gui.getChat().clearMessages(true);
	}
}
