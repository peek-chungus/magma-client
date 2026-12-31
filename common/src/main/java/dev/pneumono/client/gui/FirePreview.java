package dev.pneumono.client.gui;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.core.FireView;

/** A small screen of a burning player, which shows how high the flames are. */
final class FirePreview {
	static final float SHAPE = 16 / 9F;
	/** The flames are drawn in upright strips, because the game shows them turned a little. */
	private static final int STRIPS = 48;

	private FirePreview() {}

	/** @param drop how far the flames are moved down, as in the game */
	static void draw(Draw draw, int x, int y, int width, int height, float drop) {
		Scenery.SHARED.window(draw, x, y, width, height);
		draw.clip(x, y, x + width, y + height);
		// In dots of the monitor, or the steps would be too big.
		float dots = draw.dots();
		draw.push(x, y, 1 / dots);
		float w = width * dots, h = height * dots;
		for (int side = 0; side < 2; side++) {
			boolean right = side == 1;
			for (int i = 0; i < STRIPS; i++) {
				double from = i / (double) STRIPS, to = (i + 1) / (double) STRIPS, middle = (from + to) / 2;
				int x1 = (int) Math.round(FireView.x(right, from, SHAPE) * w), x2 = (int) Math.round(FireView.x(right, to, SHAPE) * w);
				int y1 = (int) Math.round(FireView.y(right, middle, 0, drop) * h), y2 = (int) Math.round(FireView.y(right, middle, 1, drop) * h);
				if (x2 > x1) draw.fire(x1, y1, x2, y2, (float) from, (float) to);
			}
		}
		draw.pop();
		draw.unclip();
	}
}
