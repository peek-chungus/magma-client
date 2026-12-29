package dev.pneumono.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.platform.ClientScreen;
import dev.pneumono.client.platform.Game;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.hud.HudItem;
import dev.pneumono.client.hud.HudRenderer;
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
		for (HudItem item : Modules.HUD) if (item.on()) HudRenderer.drawItem(draw, item, true);
	}

	/** Outlines go over the buttons, so a box that lies under one can still be found. */
	@Override
	protected void drawOver(Draw draw, int mouseX, int mouseY) {
		Theme theme = Theme.current();
		HudItem hovered = dragging != null ? dragging : at(mouseX, mouseY);
		for (HudItem item : Modules.HUD) {
			if (!item.on() || item.width() == 0) continue;
			draw.outline(HudRenderer.x(width, height, item) - 1, HudRenderer.y(width, height, item) - 1, HudRenderer.scaledWidth(item) + 2, HudRenderer.scaledHeight(item) + 2,
					item == hovered ? theme.accent : 0x80FFFFFF);
		}
	}

	private HudItem at(double x, double y) {
		List<HudItem> items = Modules.HUD;
		for (int i = items.size() - 1; i >= 0; i--) {
			HudItem item = items.get(i);
			if (!item.on()) continue;
			int left = HudRenderer.x(width, height, item);
			int top = HudRenderer.y(width, height, item);
			if (x >= left && y >= top && x < left + HudRenderer.scaledWidth(item) && y < top + HudRenderer.scaledHeight(item)) return item;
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
			grabX = event.x() - HudRenderer.x(width, height, item);
			grabY = event.y() - HudRenderer.y(width, height, item);
		}
		return true;
	}

	@Override
	protected boolean dragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging == null) return super.dragged(event, dx, dy);
		dragging.position.moveTo((int) (event.x() - grabX), (int) (event.y() - grabY), width, height,
				HudRenderer.scaledWidth(dragging), HudRenderer.scaledHeight(dragging), SNAP);
		return true;
	}

	@Override
	protected boolean released(MouseButtonEvent event) {
		dragging = null;
		return super.released(event);
	}

	@Override
	protected boolean scrolled(double x, double y, double scrollX, double scrollY) {
		HudItem item = at(x, y);
		if (item == null) return false;
		item.scale.set(item.scale.get() + Math.signum(scrollY) * 0.1);
		return true;
	}

	@Override
	public void removed() {
		PneumonoClient.save();
	}
}
