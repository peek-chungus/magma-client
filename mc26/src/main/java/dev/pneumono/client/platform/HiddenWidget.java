package dev.pneumono.client.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

/** Only there for the keyboard. The screen draws what belongs there and handles the mouse itself. */
public abstract class HiddenWidget extends AbstractWidget {
	protected HiddenWidget(int x, int y, int width, int height) {
		super(x, y, width, height, Component.empty());
	}

	@Override
	protected final void extractWidgetRenderState(GuiGraphicsExtractor graphics) {}

	@Override
	public final boolean isMouseOver(double x, double y) {
		return false;
	}
}
