package dev.pneumono.client.platform;

import dev.pneumono.client.gui.ThemedButtons;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;

/** The game's own title screen with its buttons and their behavior, but none of its drawing. */
public abstract class TitleBase extends TitleScreen {
	protected abstract void drawBackground(Draw draw);

	protected abstract void drawOver(Draw draw, int mouseX, int mouseY);

	@Override
	public final void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		drawBackground(new Draw(graphics));
	}

	@Override
	public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		for (GuiEventListener child : children()) {
			if (child instanceof Renderable widget) widget.render(graphics, mouseX, mouseY, partialTicks);
		}
		Draw draw = new Draw(graphics);
		ThemedButtons.paint(draw, children(), mouseX, mouseY);
		drawOver(draw, mouseX, mouseY);
	}
}
