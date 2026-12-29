package dev.pneumono.client;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.CrosshairShape;
import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Draws a crosshair of the player's own in place of the game's. All sizes are in real screen pixels. */
public final class Crosshair extends Module {
	/** The height and width the preview has in the menu. */
	private static final int PREVIEW = 26;

	public final Setting.Choice<CrosshairShape> shape = add(new Setting.Choice<>("shape", "Shape", CrosshairShape.CROSS));
	public final Setting.Num size = add(new Setting.Num("size", "Size", 8, 1, 24, 1));
	public final Setting.Num thickness = add(new Setting.Num("thickness", "Thickness", 2, 1, 8, 1));
	public final Setting.Num gap = add(new Setting.Num("gap", "Gap in the middle", 4, 0, 16, 1));
	public final Setting.Bool dot = add(new Setting.Bool("dot", "Dot in the middle", false));
	public final Setting.Bool outline = add(new Setting.Bool("outline", "Black outline", true));
	public final Setting.Num red = add(new Setting.Num("red", "Red", 80, 0, 255, 5));
	public final Setting.Num green = add(new Setting.Num("green", "Green", 255, 0, 255, 5));
	public final Setting.Num blue = add(new Setting.Num("blue", "Blue", 120, 0, 255, 5));
	public final Setting.Num opacity = add(new Setting.Num("opacity", "Opacity (%)", 100, 10, 100, 5));

	private List<CrosshairShape.Part> parts = List.of();
	/** The settings the parts were made from. */
	private int look = -1;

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

	/** Around a point of one of the client's screens, at the size it has in the game unless that is too big for its place. */
	public void drawPreview(Draw draw, int x, int y) {
		int reach = 1;
		for (CrosshairShape.Part p : parts()) reach = Math.max(reach, Math.max(Math.max(-p.x1(), p.x2()), Math.max(-p.y1(), p.y2())));
		float real = 1F / (Minecraft.getInstance().getWindow().getGuiScale() * Game.uiScale());
		draw.push(x, y, Math.min(real, PREVIEW / 2F / reach));
		draw(draw, 0, 0);
		draw.pop();
	}

	private void draw(Draw draw, int x, int y) {
		int alpha = (int) Math.round(opacity.get() * 2.55) << 24;
		int color = alpha | red.asInt() << 16 | green.asInt() << 8 | blue.asInt();
		for (CrosshairShape.Part p : parts()) draw.fill(x + p.x1(), y + p.y1(), x + p.x2(), y + p.y2(), p.outline() ? alpha : color);
	}

	/** Worked out again only when a setting changed. */
	private List<CrosshairShape.Part> parts() {
		int now = shape.get().ordinal() << 20 | size.asInt() << 15 | thickness.asInt() << 10 | gap.asInt() << 5 | (dot.get() ? 2 : 0) | (outline.get() ? 1 : 0);
		if (now != look) {
			look = now;
			parts = shape.get().parts(size.asInt(), thickness.asInt(), gap.asInt(), dot.get(), outline.get());
		}
		return parts;
	}

	/** The circle has no arms, so no gap. The dot is all middle. */
	@Override
	public List<Setting<?>> shownSettings() {
		return switch (shape.get()) {
			case CROSS, T_SHAPE -> settings();
			case CIRCLE -> settings().stream().filter(s -> s != gap).toList();
			case DOT -> settings().stream().filter(s -> s != gap && s != thickness && s != dot).toList();
		};
	}
}
