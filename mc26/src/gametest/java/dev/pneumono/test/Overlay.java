package dev.pneumono.test;

import dev.pneumono.test.mixin.StatusProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** What the game draws over the world. Named differently between Minecraft versions. */
final class Overlay {
	private Overlay() {}

	/** Whether F1 hid everything. */
	static boolean hidden(Minecraft minecraft) {
		return minecraft.gui.hud.isHidden();
	}

	/** The last line above the hotbar, or an empty text. */
	static String status(Minecraft minecraft) {
		Component text = ((StatusProbe) minecraft.gui.hud).getOverlayMessageString();
		return text == null ? "" : text.getString();
	}

	/** Popups and chat. */
	static void clearPopups(Minecraft minecraft) {
		minecraft.gui.toastManager().clear();
		minecraft.gui.hud.getChat().clearMessages(true);
	}
}
