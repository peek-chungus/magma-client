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
	private static final long REFRESH = 100_000_000L;
	private String up = "", left = "", down = "", right = "", attack = "", use = "";
	private long next;

	public KeystrokesHud() {
		super("keystrokes", "Keystrokes", "Shows the movement keys and mouse buttons you press", false, Anchor.START, Anchor.START, 4, 84, false);
	}

	/** Asking the system for the name of a key takes a while, so this only happens ten times a second. */
	@Override
	public void prepare(boolean editing) {
		long now = System.nanoTime();
		if (!editing && next != 0 && now - next < 0) return;
		next = now + REFRESH;
		Options o = Minecraft.getInstance().options;
		up = label(o.keyUp);
		left = label(o.keyLeft);
		down = label(o.keyDown);
		right = label(o.keyRight);
		attack = button(o.keyAttack);
		use = button(o.keyUse);
	}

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
		box(draw, up, o.keyUp.isDown(), step, 0, KEY, KEY);
		box(draw, left, o.keyLeft.isDown(), 0, step, KEY, KEY);
		box(draw, down, o.keyDown.isDown(), step, step, KEY, KEY);
		box(draw, right, o.keyRight.isDown(), step * 2, step, KEY, KEY);
		int half = (WIDTH - GAP) / 2;
		long now = System.nanoTime();
		box(draw, attack + " " + Clicks.LEFT.perSecond(now), o.keyAttack.isDown(), 0, step * 2, half, KEY);
		box(draw, use + " " + Clicks.RIGHT.perSecond(now), o.keyUse.isDown(), half + GAP, step * 2, half, KEY);
		box(draw, "", o.keyJump.isDown(), 0, step * 3, WIDTH, 12);
		draw.fill(WIDTH / 2 - 10, step * 3 + 5, WIDTH / 2 + 10, step * 3 + 7, o.keyJump.isDown() ? 0xFF000000 : TEXT);
	}

	private static String label(KeyMapping key) {
		return KeyLabel.of(key.saveString(), key.getTranslatedKeyMessage().getString());
	}

	/** Attack and use can be swapped, or on a key. */
	private static String button(KeyMapping key) {
		return switch (key.saveString()) {
			case "key.mouse.left" -> "L";
			case "key.mouse.right" -> "R";
			default -> label(key);
		};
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
