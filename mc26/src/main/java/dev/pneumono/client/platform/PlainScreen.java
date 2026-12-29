package dev.pneumono.client.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The game's title screen, which draws what every screen draws, without its own logo and texts. */
public interface PlainScreen {
	void pneumono$drawPlain(GuiGraphicsExtractor graphics);
}
