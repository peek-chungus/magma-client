package dev.pneumono.client.platform;

import dev.pneumono.core.LeftToRight;
import dev.pneumono.core.UiScale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** The 2D drawing the client needs, in one shape for every Minecraft version. */
public final class Draw {
	private final GuiGraphicsExtractor graphics;
	private final Font font = Minecraft.getInstance().font;

	private final float scale;

	public Draw(GuiGraphicsExtractor graphics) {
		this(graphics, 1);
	}

	private Draw(GuiGraphicsExtractor graphics, float scale) {
		this.graphics = graphics;
		this.scale = scale;
	}

	/** Everything drawn through the result is resized, and its screen size grows to match. Call {@link #pop} when done. */
	public Draw scaled(float scale) {
		push(0, 0, scale);
		return new Draw(graphics, scale);
	}

	public int screenWidth() {
		return UiScale.units(graphics.guiWidth(), scale);
	}

	public int screenHeight() {
		return UiScale.units(graphics.guiHeight(), scale);
	}

	/** How wide a text is once it is drawn. Arabic letters join up then, and joined ones have another width. */
	public static int width(Font font, String text) {
		return LeftToRight.is(text) ? font.width(text) : font.width(Language.getInstance().getVisualOrder(FormattedText.of(text)));
	}

	public int textWidth(String text) {
		return width(font, text);
	}

	public void text(String text, int x, int y, int color) {
		text(text, x, y, color, true);
	}

	public void plainText(String text, int x, int y, int color) {
		text(text, x, y, color, false);
	}

	private void text(String text, int x, int y, int color, boolean shadow) {
		if (LeftToRight.is(text)) graphics.text(font, FormattedCharSequence.forward(text, Style.EMPTY), x, y, color, shadow);
		else graphics.text(font, text, x, y, color, shadow);
	}

	public int textWidth(Component text) {
		return font.width(text);
	}

	public void plainText(Component text, int x, int y, int color) {
		graphics.text(font, text, x, y, color, false);
	}

	public void centeredText(String text, int x, int y, int color) {
		text(text, x - textWidth(text) / 2, y, color);
	}

	public void fill(int x1, int y1, int x2, int y2, int color) {
		graphics.fill(x1, y1, x2, y2, color);
	}

	public void outline(int x, int y, int width, int height, int color) {
		graphics.outline(x, y, width, height, color);
	}

	public void item(ItemStack stack, int x, int y) {
		graphics.item(stack, x, y);
	}

	public void clip(int x1, int y1, int x2, int y2) {
		graphics.enableScissor(x1, y1, x2, y2);
	}

	public void unclip() {
		graphics.disableScissor();
	}

	public void push(int x, int y, float scale) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
	}

	public void pop() {
		graphics.pose().popMatrix();
	}
}
