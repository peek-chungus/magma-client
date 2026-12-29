package dev.pneumono.test;

import net.minecraft.client.Minecraft;

/** What the game draws over the world. Named differently between Minecraft versions. */
final class Overlay {
	private Overlay() {}

	/** Whether F1 hid everything. */
	static boolean hidden(Minecraft minecraft) {
		return minecraft.gui.hud.isHidden();
	}

	/** Popups and chat. */
	static void clearPopups(Minecraft minecraft) {
		minecraft.gui.toastManager().clear();
		minecraft.gui.hud.getChat().clearMessages(true);
	}
}
