package dev.pneumono.client;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;
import net.minecraft.client.Minecraft;

/** Draws a crosshair of the player's own in place of the game's. All sizes are in real screen pixels. */
public final class Crosshair extends Module {
	public enum Shape { CROSS, T_SHAPE, CIRCLE, DOT }

	private static final int OUTLINE = 0x000000;

	public final Setting.Choice<Shape> shape = add(new Setting.Choice<>("shape", "Shape", Shape.CROSS));
	public final Setting.Num size = add(new Setting.Num("size", "Size", 8, 1, 24, 1));
	public final Setting.Num thickness = add(new Setting.Num("thickness", "Thickness", 2, 1, 8, 1));
	public final Setting.Num gap = add(new Setting.Num("gap", "Gap in the middle", 4, 0, 16, 1));
	public final Setting.Bool dot = add(new Setting.Bool("dot", "Dot in the middle", false));
	public final Setting.Bool outline = add(new Setting.Bool("outline", "Black outline", true));
	public final Setting.Num red = add(new Setting.Num("red", "Red", 80, 0, 255, 5));
	public final Setting.Num green = add(new Setting.Num("green", "Green", 255, 0, 255, 5));
	public final Setting.Num blue = add(new Setting.Num("blue", "Blue", 120, 0, 255, 5));
	public final Setting.Num opacity = add(new Setting.Num("opacity", "Opacity (%)", 100, 10, 100, 5));

	Crosshair() {
		super("crosshair", "Crosshair", "Your own shape, size and color for the aiming cross", Category.VISUAL, false);
	}

	/** In the middle of the screen, on a Draw at the game's own GUI size. */
	public void drawOnScreen(Draw draw) {
		var window = Minecraft.getInstance().getWindow();
		draw.push(0, 0, 1F / window.getGuiScale());
		draw(draw, window.getWidth() / 2, window.getHeight() / 2);
		draw.pop();
	}

	/** Around a point of one of the client's screens, at the size it has in the game. */
	public void drawPreview(Draw draw, int x, int y) {
		draw.push(x, y, 1F / (Minecraft.getInstance().getWindow().getGuiScale() * Game.uiScale()));
		draw(draw, 0, 0);
		draw.pop();
	}

	private void draw(Draw draw, int x, int y) {
		int alpha = (int) Math.round(opacity.get() * 2.55) << 24;
		if (outline.get()) parts(draw, x, y, 1, alpha | OUTLINE);
		parts(draw, x, y, 0, alpha | red.asInt() << 16 | green.asInt() << 8 | blue.asInt());
	}

	/** Every part, made bigger by {@code grow} on each side. */
	private void parts(Draw draw, int x, int y, int grow, int color) {
		int t = thickness.asInt();
		int left = x - t / 2;
		int top = y - t / 2;
		int near = gap.asInt();
		int far = near + size.asInt();
		switch (shape.get()) {
			case CROSS, T_SHAPE -> {
				if (shape.get() == Shape.CROSS) part(draw, left, top - far, left + t, top - near, grow, color);
				part(draw, left, top + t + near, left + t, top + t + far, grow, color);
				part(draw, left - far, top, left - near, top + t, grow, color);
				part(draw, left + t + near, top, left + t + far, top + t, grow, color);
			}
			case CIRCLE -> ring(draw, x, y, far + grow, Math.max(0, far - t - grow), color);
			case DOT -> {
				int half = size.asInt() / 2;
				part(draw, x - half, y - half, x - half + size.asInt(), y - half + size.asInt(), grow, color);
			}
		}
		// Without a gap the arms meet, so the middle belongs to them.
		boolean joined = near == 0 && (shape.get() == Shape.CROSS || shape.get() == Shape.T_SHAPE);
		if (joined || dot.get() && shape.get() != Shape.DOT) part(draw, left, top, left + t, top + t, grow, color);
	}

	private static void part(Draw draw, int x1, int y1, int x2, int y2, int grow, int color) {
		draw.fill(x1 - grow, y1 - grow, x2 + grow, y2 + grow, color);
	}

	private static void ring(Draw draw, int x, int y, int outer, int inner, int color) {
		for (int row = -outer; row < outer; row++) {
			int far = halfWidth(outer, row);
			int near = halfWidth(inner, row);
			if (near == 0) {
				draw.fill(x - far, y + row, x + far, y + row + 1, color);
			} else {
				draw.fill(x - far, y + row, x - near, y + row + 1, color);
				draw.fill(x + near, y + row, x + far, y + row + 1, color);
			}
		}
	}

	/** Half the width of a circle in the row of pixels that starts this far below its middle. */
	private static int halfWidth(int radius, int row) {
		double y = row + 0.5;
		return Math.abs(y) >= radius ? 0 : (int) Math.round(Math.sqrt(radius * radius - y * y));
	}
}
