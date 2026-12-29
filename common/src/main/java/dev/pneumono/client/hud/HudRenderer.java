package dev.pneumono.client.hud;

import dev.pneumono.client.platform.ClientScreen;
import dev.pneumono.client.platform.Game;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.Modules;
import dev.pneumono.core.HudPosition;

public final class HudRenderer {
	/** Behind a box whose background is on. */
	public static final int BACKGROUND = 0x80000000;

	private HudRenderer() {}

	public static void draw(Draw draw) {
		if (Game.screen() instanceof ClientScreen screen && screen.hidesHud() || Game.debugScreen()) return;
		Draw scaled = draw.scaled(Game.uiScale());
		for (HudItem item : Modules.HUD) {
			if (item.on()) drawItem(scaled, item, false);
		}
		scaled.pop();
	}

	public static void drawItem(Draw draw, HudItem item, boolean editing) {
		item.prepare(editing);
		if (item.width() == 0) return;
		float scale = item.scale.get().floatValue();
		draw.push(x(draw.screenWidth(), draw.screenHeight(), item), y(draw.screenWidth(), draw.screenHeight(), item), scale);
		if (item.background.get()) draw.fill(0, 0, item.width(), item.height(), BACKGROUND);
		item.draw(draw);
		draw.pop();
	}

	public static int x(int screenWidth, int screenHeight, HudItem item) {
		int x = item.position.x(screenWidth, scaledWidth(item));
		return meetsArmor(screenWidth, screenHeight, item) ? besideArmor(screenWidth, item) : x;
	}

	public static int y(int screenWidth, int screenHeight, HudItem item) {
		int y = item.position.y(screenHeight, scaledHeight(item));
		if (item == Modules.SPRINT_STATUS && item.position.isDefault()) return above(Modules.ITEMS, above(Modules.FOOD, y, screenWidth, screenHeight), screenWidth, screenHeight);
		if (!meetsArmor(screenWidth, screenHeight, item)) return y;
		// Beside the armor box there may only be room above the hotbar, hearts and food.
		boolean overHotbar = besideArmor(screenWidth, item) < screenWidth / 2 + 95 / Game.uiScale();
		return overHotbar ? Math.max(0, Math.min(y, screenHeight - (int) (52 / Game.uiScale()) - scaledHeight(item))) : y;
	}

	/**
	 * In a narrow window the armor box reaches into the bottom right corner, where the clock and potion timers start. Above it
	 * is the server's sidebar, so they go to its left. Boxes the player moved stay where they are.
	 */
	private static boolean meetsArmor(int screenWidth, int screenHeight, HudItem item) {
		HudItem armor = Modules.ARMOR;
		if (item == armor || !armor.on() || armor.width() == 0 || !armor.position.isDefault() || !item.position.isDefault()) return false;
		int x = item.position.x(screenWidth, scaledWidth(item));
		int y = item.position.y(screenHeight, scaledHeight(item));
		int armorX = armor.position.x(screenWidth, scaledWidth(armor));
		int armorY = armor.position.y(screenHeight, scaledHeight(armor));
		return x < armorX + scaledWidth(armor) && armorX < x + scaledWidth(item) && y < armorY + scaledHeight(armor) && armorY < y + scaledHeight(item);
	}

	/** In a narrow window the food and item boxes reach into the bottom left corner, where the sprint status starts. */
	private static int above(HudItem box, int y, int screenWidth, int screenHeight) {
		HudItem status = Modules.SPRINT_STATUS;
		if (!box.on() || box.width() == 0 || !box.position.isDefault()) return y;
		int boxX = box.position.x(screenWidth, scaledWidth(box));
		int boxY = box.position.y(screenHeight, scaledHeight(box));
		boolean meets = boxX < status.position.x(screenWidth, scaledWidth(status)) + scaledWidth(status) && y + scaledHeight(status) > boxY;
		return meets ? Math.max(0, boxY - HudPosition.MARGIN - scaledHeight(status)) : y;
	}

	private static int besideArmor(int screenWidth, HudItem item) {
		return Math.max(0, Modules.ARMOR.position.x(screenWidth, scaledWidth(Modules.ARMOR)) - HudPosition.MARGIN - scaledWidth(item));
	}

	public static int scaledWidth(HudItem item) {
		return (int) Math.ceil(item.width() * item.scale.get());
	}

	public static int scaledHeight(HudItem item) {
		return (int) Math.ceil(item.height() * item.scale.get());
	}
}
