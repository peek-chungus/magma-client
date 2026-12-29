package dev.pneumono.client.gui;

import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.core.Theme;
import net.minecraft.client.Minecraft;

/** What every client menu draws behind its content. */
final class Backdrop {
	private Backdrop() {}

	/** Outside a world this draws the volcano and returns true. In a world the caller decides what goes over the game. */
	static boolean draw(Draw draw) {
		if (Minecraft.getInstance().level != null) return false;
		VolcanoBackground.SHARED.draw(draw, Modules.LOOK.moving.get());
		return true;
	}

	static void window(Draw draw, int x1, int y1, int x2, int y2) {
		Theme theme = Theme.current();
		draw.fill(x1, y1, x2, y2, Theme.alpha(theme.panel, 0xEC));
		draw.fill(x1, y1, x2, y1 + 1, theme.accent);
	}

	static void centered(Draw draw, String text, int x, int y, int color) {
		draw.plainText(text, x - draw.textWidth(text) / 2, y, color);
	}

	/** A message that stays readable over whatever is under it. */
	static void banner(Draw draw, String text, int x, int y) {
		Theme theme = Theme.current();
		int half = draw.textWidth(text) / 2 + 6;
		draw.fill(x - half, y - 4, x + half, y + 12, theme.accent);
		centered(draw, text, x, y, theme.onAccent);
	}
}
