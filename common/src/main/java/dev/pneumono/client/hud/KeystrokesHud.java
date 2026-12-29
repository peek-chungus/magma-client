package dev.pneumono.client.hud;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.Clicks;
import dev.pneumono.core.HudPosition.Anchor;
import dev.pneumono.core.KeyLabel;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

public final class KeystrokesHud extends HudItem {
	private static final int KEY = 20;
	private static final int GAP = 2;
	private static final int WIDTH = KEY * 3 + GAP * 2;

	public KeystrokesHud() {
		super("keystrokes", "Keystrokes", "Shows the movement keys and mouse buttons you press", false, Anchor.START, Anchor.START, 4, 84, false);
	}

	@Override public void prepare(boolean editing) {}

	@Override public int width() {
		return WIDTH;
	}

	@Override public int height() {
		return KEY * 3 + GAP * 3 + 12;
	}

	@Override
	public void draw(Draw draw) {
		Options o = Minecraft.getInstance().options;
		int step = KEY + GAP;
		key(draw, o.keyUp, step, 0, KEY, KEY);
		key(draw, o.keyLeft, 0, step, KEY, KEY);
		key(draw, o.keyDown, step, step, KEY, KEY);
		key(draw, o.keyRight, step * 2, step, KEY, KEY);
		int half = (WIDTH - GAP) / 2;
		long now = System.nanoTime();
		box(draw, "L " + Clicks.LEFT.perSecond(now), o.keyAttack.isDown(), 0, step * 2, half, KEY);
		box(draw, "R " + Clicks.RIGHT.perSecond(now), o.keyUse.isDown(), half + GAP, step * 2, half, KEY);
		box(draw, "", o.keyJump.isDown(), 0, step * 3, WIDTH, 12);
		draw.fill(WIDTH / 2 - 10, step * 3 + 5, WIDTH / 2 + 10, step * 3 + 7, o.keyJump.isDown() ? 0xFF000000 : TEXT);
	}

	private static void key(Draw draw, KeyMapping key, int x, int y, int w, int h) {
		box(draw, KeyLabel.of(key.saveString(), key.getTranslatedKeyMessage().getString()), key.isDown(), x, y, w, h);
	}

	private static void box(Draw draw, String label, boolean down, int x, int y, int w, int h) {
		draw.fill(x, y, x + w, y + h, down ? 0xC0FFFFFF : BACK);
		int color = down ? 0xFF000000 : TEXT;
		int width = draw.textWidth(label);
		if (width <= w - 2) {
			draw.plainText(label, x + (w - width) / 2, y + (h - 8) / 2, color);
			return;
		}
		float fit = (w - 2) / (float) width;
		draw.push(x + 1, y + Math.round((h - 8 * fit) / 2), fit);
		draw.plainText(label, 0, 0, color);
		draw.pop();
	}
}
