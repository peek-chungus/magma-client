package dev.pneumono.client.platform;

import dev.pneumono.client.gui.ThemedButtons;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;

/** The game's own title screen with its buttons and their behavior, but none of its drawing. */
public abstract class TitleBase extends TitleScreen {
	protected abstract void drawBackground(Draw draw);

	protected abstract void drawOver(Draw draw, int mouseX, int mouseY);

	@Override
	public final void extractBackground(GuiGraphicsExtractor graphics) {
		drawBackground(new Draw(graphics));
	}

	@Override
	public final void extractRenderState(GuiGraphicsExtractor graphics) {
		for (GuiEventListener child : children()) {
			if (child instanceof Renderable widget) widget.extractRenderState(graphics);
		}
		Draw draw = new Draw(graphics);
		ThemedButtons.paint(draw, children(), graphics.mouseX(), graphics.mouseY());
		drawOver(draw, graphics.mouseX(), graphics.mouseY());
	}
}
