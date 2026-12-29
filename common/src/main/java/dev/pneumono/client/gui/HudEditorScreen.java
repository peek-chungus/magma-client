package dev.pneumono.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.platform.ClientScreen;
import dev.pneumono.client.platform.Game;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.hud.HudItem;
import dev.pneumono.client.hud.HudRenderer;
import dev.pneumono.core.HudLayout;
import dev.pneumono.core.Theme;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Drag boxes to move them, scroll over one to resize it, right-click to reset it. */
public final class HudEditorScreen extends ClientScreen {
	private static final int SNAP = 4;
	private HudItem dragging;
	private double grabX;
	private double grabY;
	/** What the wheel resizes. A box that gets smaller can slip away from under the mouse, so it stays the one until the mouse moves. */
	private HudItem resizing;
	private double wheelX;
	private double wheelY;

	public HudEditorScreen(Screen parent) {
		super(Component.literal("Edit HUD"), parent);
	}

	@Override
	public boolean hidesHud() {
		return true;
	}

	@Override
	protected void build() {
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 + 2, height / 2 + 14, 80, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Presets"), b -> Game.setScreen(new HudPresetScreen(this))).bounds(width / 2 - 82, height / 2 + 14, 80, 20).build());
	}

	@Override
	protected boolean drawBackground(Draw draw) {
		Backdrop.draw(draw);
		draw.fill(0, 0, width, height, 0x60000000);
		return true;
	}

	@Override
	protected void drawUnder(Draw draw, int mouseX, int mouseY) {
		draw.centeredText("Drag to move, scroll to resize, right-click to reset", width / 2, height / 2 - 24, 0xFFFFFFFF);
		if (Modules.HUD.stream().noneMatch(item -> item.on() && item.hasTile())) draw.centeredText("Turn on some HUD features first", width / 2, height / 2 - 38, 0xFFFFAB91);
		HudRenderer.OWN.draw(draw, width, height, true);
	}

	/**
	 * Outlines go over the buttons, so a box that lies under one can still be found. They show the space that is kept free for
	 * the most a box can show, because that is what the other boxes keep clear of.
	 */
	@Override
	protected void drawOver(Draw draw, int mouseX, int mouseY) {
		Theme theme = Theme.current();
		HudItem hovered = dragging != null ? dragging : at(mouseX, mouseY);
		for (HudItem item : Modules.HUD) {
			HudLayout.Box box = HudRenderer.OWN.box(item);
			if (box.shown()) outline(draw, box, item == hovered ? theme.accent : 0x80FFFFFF);
		}
	}

	/** Around the content as well, because a fifth potion needs more than the usual space. */
	private static void outline(Draw draw, HudLayout.Box box, int color) {
		int left = Math.min(box.left(), box.x()) - 1;
		int top = Math.min(box.top(), box.y()) - 1;
		int right = Math.max(box.left() + box.fullWidth(), box.x() + box.width()) + 1;
		int bottom = Math.max(box.top() + box.fullHeight(), box.y() + box.height()) + 1;
		draw.outline(left, top, right - left, bottom - top, color);
	}

	/** The box whose content is under the mouse, or else the one whose free space is. */
	private HudItem at(double x, double y) {
		HudItem out = null;
		for (HudItem item : Modules.HUD) {
			HudLayout.Box box = HudRenderer.OWN.box(item);
			if (box.shown() && inside(x - box.x(), y - box.y(), box.width(), box.height())) out = item;
		}
		if (out != null) return out;
		for (HudItem item : Modules.HUD) {
			HudLayout.Box box = HudRenderer.OWN.box(item);
			if (box.shown() && inside(x - box.left(), y - box.top(), box.fullWidth(), box.fullHeight())) out = item;
		}
		return out;
	}

	private static boolean inside(double x, double y, int width, int height) {
		return x >= 0 && y >= 0 && x < width && y < height;
	}

	@Override
	protected boolean clicked(MouseButtonEvent event, boolean doubleClick) {
		// A box can lie under a button. The button wins, and a right click still resets the box.
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && super.clicked(event, doubleClick)) return true;
		HudItem item = at(event.x(), event.y());
		if (item == null) return false;
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			item.position.reset();
			item.scale.reset();
		} else if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			dragging = item;
			grabX = event.x() - HudRenderer.OWN.box(item).left();
			grabY = event.y() - HudRenderer.OWN.box(item).top();
		}
		return true;
	}

	@Override
	protected boolean dragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging == null) return super.dragged(event, dx, dy);
		HudRenderer.OWN.drag(dragging, (int) (event.x() - grabX), (int) (event.y() - grabY), SNAP);
		return true;
	}

	@Override
	protected boolean released(MouseButtonEvent event) {
		drop();
		return super.released(event);
	}

	@Override
	protected boolean scrolled(double x, double y, double scrollX, double scrollY) {
		if (x != wheelX || y != wheelY) resizing = at(x, y);
		wheelX = x;
		wheelY = y;
		if (resizing == null) return false;
		resizing.scale.set(resizing.scale.get() + Math.signum(scrollY) * 0.1);
		return true;
	}

	private void drop() {
		dragging = null;
		HudRenderer.OWN.drop();
	}

	@Override
	public void removed() {
		drop();
		PneumonoClient.save();
	}
}
