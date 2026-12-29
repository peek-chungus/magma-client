package dev.pneumono.client.hud;

import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.ClientScreen;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.HudLayout;
import dev.pneumono.core.HudPosition;
import dev.pneumono.core.HudPreset;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.world.entity.HumanoidArm;

/** Draws the HUD boxes, each at the place that {@link HudLayout} finds for it. */
public final class HudRenderer {
	/** Behind a box whose background is on. */
	private static final int BACKGROUND = 0x80000000;

	/** The player's own HUD, in the game and in the editor. */
	public static final HudRenderer OWN = new HudRenderer();

	private final HudLayout layout = new HudLayout(Modules.HUD.size());
	private final boolean[] backgrounds = new boolean[Modules.HUD.size()];

	public static void draw(Draw draw) {
		if (Game.screen() instanceof ClientScreen screen && screen.hidesHud() || Game.debugScreen()) return;
		Draw scaled = draw.scaled(Game.uiScale());
		OWN.draw(scaled, scaled.screenWidth(), scaled.screenHeight(), false);
		scaled.pop();
	}

	/** Draws the boxes as the player has set them up. In the editor, a box with nothing to show gets a sample. */
	public void draw(Draw draw, int screenWidth, int screenHeight, boolean editing) {
		for (int i = 0; i < backgrounds.length; i++) {
			HudItem item = Modules.HUD.get(i);
			prepare(i, item.on(), item.position, item.scale.get(), item.background.get(), editing);
		}
		drawBoxes(draw, screenWidth, screenHeight);
	}

	/** Draws the boxes as a preset would set them up, without changing anything. */
	public void draw(Draw draw, int screenWidth, int screenHeight, HudPreset preset) {
		for (int i = 0; i < backgrounds.length; i++) {
			HudItem item = Modules.HUD.get(i);
			HudPreset.Box box = preset.box(item.id);
			if (box == null) prepare(i, false, item.position, 1, false, true);
			else prepare(i, box.on() && item.lockedBy() == null, box.position(item), box.scale() / 100.0, box.background(), true);
		}
		drawBoxes(draw, screenWidth, screenHeight);
	}

	private void prepare(int i, boolean shown, HudPosition position, double scale, boolean background, boolean editing) {
		HudItem item = Modules.HUD.get(i);
		if (shown) item.prepare(editing);
		backgrounds[i] = background;
		layout.box(i).set(position, shown, scale, item.width(), item.height(), item.fullWidth(), item.fullHeight());
	}

	private void drawBoxes(Draw draw, int screenWidth, int screenHeight) {
		Options options = Minecraft.getInstance().options;
		layout.place(screenWidth, screenHeight, 1 / Game.uiScale(), options.mainHand().get() == HumanoidArm.LEFT, options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR);
		for (int i = 0; i < backgrounds.length; i++) {
			HudItem item = Modules.HUD.get(i);
			HudLayout.Box box = layout.box(i);
			if (!box.shown()) continue;
			item.limit((int) (box.room() / box.scale()));
			draw.push(box.x(), box.y(), (float) box.scale());
			if (backgrounds[i]) draw.fill(0, 0, item.width(), item.height(), BACKGROUND);
			item.draw(draw);
			draw.pop();
		}
	}

	/** Moves a box to where the player drags it, in line with a box or an edge that is within reach. */
	public void drag(HudItem item, int x, int y, int screenWidth, int screenHeight, int reach) {
		HudLayout.Box box = box(item);
		int lined = layout.alongX(box, x, y, reach);
		item.position.moveTo(lined, layout.alongY(box, lined, y, reach), screenWidth, screenHeight, box.width(), box.height(), reach);
	}

	/** Where a box was drawn last. */
	public HudLayout.Box box(HudItem item) {
		return layout.box(Modules.HUD.indexOf(item));
	}
}
