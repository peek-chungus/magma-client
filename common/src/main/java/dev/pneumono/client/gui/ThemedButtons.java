package dev.pneumono.client.gui;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Repaints normal buttons in the theme's colors. They stay the game's own buttons underneath, so sounds, keyboard control,
 * tooltips and the narrator keep working, and buttons added by other mods match too.
 */
public final class ThemedButtons {
	/** The text of a switched-off button without the game's gray, and what it was made from. */
	private record Plain(Component from, Component text) {}

	private static final Map<Button, Plain> SWITCHED_OFF = new WeakHashMap<>();

	private ThemedButtons() {}

	static boolean themed(GuiEventListener child) {
		return child instanceof Button button && !(button instanceof PlainTextButton) && !icon(button) && Game.visible(button);
	}

	/** Painting over these would hide their icon. The class alone does not tell: 26.4's quit button is an icon button with text. */
	static boolean icon(Button button) {
		return button.getWidth() == button.getHeight() || button instanceof SpriteIconButton && button.getWidth() <= 24;
	}

	/** The mouse is passed in because a screen can be drawn at another size than the game thinks. */
	public static void paint(Draw draw, List<? extends GuiEventListener> children, int mouseX, int mouseY) {
		Theme theme = Theme.current();
		for (GuiEventListener child : children) {
			if (themed(child)) paint(draw, theme, (Button) child, child.isMouseOver(mouseX, mouseY));
		}
	}

	/** The game makes the text of a switched-off button gray itself, which does not go with every theme. */
	private static Component plain(Button button) {
		Component message = button.getMessage();
		Plain known = SWITCHED_OFF.get(button);
		if (known == null || known.from != message) SWITCHED_OFF.put(button, known = new Plain(message, Component.literal(message.getString())));
		return known.text;
	}

	/** Whether the player went to this button with the keyboard. A click also leaves it focused, but it must not stay lit then. */
	static boolean byKeyboard(Button button) {
		return button.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
	}

	private static void paint(Draw draw, Theme theme, Button button, boolean hovered) {
		int x = button.getX();
		int y = button.getY();
		int right = x + button.getWidth();
		int bottom = y + button.getHeight();
		boolean lit = button.active && (hovered || byKeyboard(button));
		draw.fill(x, y, right, bottom, lit ? theme.accent : button.active ? theme.hover : theme.panel);
		draw.fill(x, bottom - 1, right, bottom, lit ? theme.lavaCool : button.active ? theme.dim : theme.hover);
		Component label = button.active ? button.getMessage() : plain(button);
		int width = draw.textWidth(label);
		int color = lit ? theme.onAccent : button.active ? theme.text : theme.dim;
		int textY = y + (button.getHeight() - 8) / 2;
		if (width <= button.getWidth() - 6) {
			draw.plainText(label, x + (button.getWidth() - width) / 2, textY, color);
			return;
		}
		draw.clip(x + 3, y, right - 3, bottom);
		draw.plainText(label, x + 3, textY, color);
		draw.unclip();
	}
}
