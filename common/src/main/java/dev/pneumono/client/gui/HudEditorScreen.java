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

import java.util.List;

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

	/** Outlines go over the buttons, so a box that lies under one can still be found. */
	@Override
	protected void drawOver(Draw draw, int mouseX, int mouseY) {
		Theme theme = Theme.current();
		HudItem hovered = dragging != null ? dragging : at(mouseX, mouseY);
		for (HudItem item : Modules.HUD) {
			HudLayout.Box box = HudRenderer.OWN.box(item);
			if (box.shown()) draw.outline(box.x() - 1, box.y() - 1, box.width() + 2, box.height() + 2, item == hovered ? theme.accent : 0x80FFFFFF);
		}
	}

	private HudItem at(double x, double y) {
		List<HudItem> items = Modules.HUD;
		for (int i = items.size() - 1; i >= 0; i--) {
			HudLayout.Box box = HudRenderer.OWN.box(items.get(i));
			if (box.shown() && x >= box.x() && y >= box.y() && x < box.x() + box.width() && y < box.y() + box.height()) return items.get(i);
		}
		return null;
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
			grabX = event.x() - HudRenderer.OWN.box(item).x();
			grabY = event.y() - HudRenderer.OWN.box(item).y();
		}
		return true;
	}

	@Override
	protected boolean dragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging == null) return super.dragged(event, dx, dy);
		HudRenderer.OWN.drag(dragging, (int) (event.x() - grabX), (int) (event.y() - grabY), width, height, SNAP);
		return true;
	}

	@Override
	protected boolean released(MouseButtonEvent event) {
		dragging = null;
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

	@Override
	public void removed() {
		PneumonoClient.save();
	}
}
