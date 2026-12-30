package dev.pneumono.test;

import dev.pneumono.client.platform.Game;
import dev.pneumono.test.mixin.StatusProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.stream.Collectors;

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

	/** The note of the client in the corner of the screen, or an empty text. */
	@SuppressWarnings("unchecked")
	static String note(Minecraft minecraft) {
		try {
			var id = Game.class.getDeclaredField("NOTE");
			id.setAccessible(true);
			SystemToast toast = minecraft.gui.toastManager().getToast(SystemToast.class, id.get(null));
			if (toast == null) return "";
			return ((List<FormattedCharSequence>) read(toast, "titleLines")).stream().map(Letters::words).collect(Collectors.joining(" ")) + ": " + ((List<FormattedCharSequence>) read(toast, "messageLines")).stream().map(Letters::words).collect(Collectors.joining(" "));
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static Object read(SystemToast toast, String name) throws ReflectiveOperationException {
		var field = SystemToast.class.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(toast);
	}

	/** Popups and chat. */
	static void clearPopups(Minecraft minecraft) {
		minecraft.gui.toastManager().clear();
		minecraft.gui.hud.getChat().clearMessages(true);
	}
}
