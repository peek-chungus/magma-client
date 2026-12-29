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

	/** Hides everything, or shows it again, like F1. */
	static void hide(Minecraft minecraft, boolean hide) {
		if (hidden(minecraft) != hide) minecraft.gui.hud.toggle();
	}

	/** The last line above the hotbar, or an empty text. */
	static String status(Minecraft minecraft) {
		Component text = ((StatusProbe) minecraft.gui.hud).getOverlayMessageString();
		return text == null ? "" : text.getString();
	}

	/** How dark the edge of the screen is, from 0 to 1, until the next tick. */
	static void darkEdge(Minecraft minecraft, float darkness) {
		minecraft.gui.hud.vignetteBrightness = darkness;
	}

	/** Popups and chat. */
	static void clearPopups(Minecraft minecraft) {
		minecraft.gui.toastManager().clear();
		minecraft.gui.hud.getChat().clearMessages(true);
	}
}
