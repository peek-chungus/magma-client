package dev.pneumono.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.ClientScreen;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.visual.Fog;
import dev.pneumono.core.Setting;
import dev.pneumono.core.Theme;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Fog settings in a side panel, with the world in clear view so that every change shows right away. */
public final class FogEditorScreen extends ClientScreen {
	private static final int LEFT = 8;
	private static final int WIDTH = 176;
	private static final int TOP = 8;
	private static final int FIRST_ROW = TOP + 20;
	private static final int ROW = 22;
	private static final String NOT_HERE = "Water, lava, snow and Blindness keep their own fog";

	private final Fog fog = Modules.FOG;
	private final List<Setting<?>> settings = fog.settings();
	private final List<KeyStop> stops = new ArrayList<>();
	private Setting.Num dragging;
	private Button onOff;
	private Button reset;
	/** The server that {@link #lockText} was written for. */
	private String lock;
	private String lockText;

	public FogEditorScreen(Screen parent) {
		super(Component.literal("Edit fog"), parent);
	}

	private int rowsBottom() {
		return FIRST_ROW + settings.size() * ROW;
	}

	/** For the line at the bottom, see below. */
	@Override
	protected int neededWidth() {
		return 320;
	}

	@Override
	protected int neededHeight() {
		return rowsBottom() + 28 + TOP;
	}

	@Override
	protected void build() {
		stops.clear();
		for (int i = 0; i < settings.size(); i++) {
			Setting<?> s = settings.get(i);
			stops.add(addRenderableWidget(KeyStop.of(LEFT, FIRST_ROW + i * ROW, WIDTH, ROW, () -> s, event -> {
				// The same goes for the mouse, see below.
				if (fog.lockedBy() != null || !KeyStop.change(s, event)) return false;
				changed(s);
				return true;
			})));
		}
		int y = rowsBottom() + 4;
		int w = (WIDTH - 16) / 3;
		onOff = addRenderableWidget(Button.builder(onOff(), b -> {
			fog.enabled.toggle();
			b.setMessage(onOff());
		}).bounds(LEFT + 4, y, w, 20).build());
		reset = addRenderableWidget(Button.builder(Component.literal("Reset"), b -> settings.forEach(Setting::reset)).bounds(LEFT + 8 + w, y, w, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(LEFT + 12 + 2 * w, y, w, 20).build());
	}

	private Component onOff() {
		return Component.literal(fog.on() ? "Fog: on" : "Fog: off");
	}

	@Override
	public boolean hidesHud() {
		return true;
	}

	@Override
	protected boolean drawBackground(Draw draw) {
		return true;
	}

	@Override
	protected void drawUnder(Draw draw, int mouseX, int mouseY) {
		Theme theme = Theme.current();
		boolean locked = fog.lockedBy() != null;
		onOff.active = reset.active = !locked;
		Backdrop.window(draw, LEFT, TOP, LEFT + WIDTH, rowsBottom() + 28);
		draw.plainText("Edit fog", LEFT + 6, TOP + 6, theme.accent);
		int color = 0xFF000000 | fog.red.asInt() << 16 | fog.green.asInt() << 8 | fog.blue.asInt();
		draw.fill(LEFT + WIDTH - 24, TOP + 4, LEFT + WIDTH - 6, TOP + 16, color);
		for (int i = 0; i < settings.size(); i++) {
			Setting<?> s = settings.get(i);
			int y = FIRST_ROW + i * ROW;
			int text = locked || isColor(s) && !fog.color.get() ? theme.dim : theme.text;
			if (stops.get(i).chosen()) draw.fill(LEFT + 2, y - 1, LEFT + WIDTH - 2, y + ROW - 1, theme.hover);
			draw.plainText(s.name, LEFT + 6, y + 2, text);
			draw.plainText(s.display(), LEFT + WIDTH - 6 - draw.textWidth(s.display()), y + 2, text);
			if (s instanceof Setting.Num n) {
				int x = sliderLeft() + (int) (n.fraction() * (sliderRight() - sliderLeft()));
				draw.fill(sliderLeft(), y + 15, sliderRight(), y + 17, theme.dim);
				draw.fill(sliderLeft(), y + 15, x, y + 17, text == theme.dim ? theme.dim : theme.accent);
				draw.fill(x - 2, y + 12, x + 2, y + 20, text);
			}
		}
		String banner = locked ? lockText() : fog.on() && !fog.showing() ? NOT_HERE : "";
		if (!banner.isEmpty()) Backdrop.banner(draw, banner, Math.max(width / 2, draw.textWidth(banner) / 2 + 8), height - 20);
	}

	private String lockText() {
		if (!fog.lockedBy().equals(lock)) {
			lock = fog.lockedBy();
			lockText = "Off while you are on " + lock + ", because of its rules";
		}
		return lockText;
	}

	private boolean isColor(Setting<?> s) {
		return s == fog.red || s == fog.green || s == fog.blue;
	}

	/** Moving a slider that does nothing yet would look broken, so a change also switches on what it needs. */
	private void changed(Setting<?> s) {
		if (isColor(s)) fog.color.set(true);
		fog.enabled.set(true);
		onOff.setMessage(onOff());
	}

	private static int sliderLeft() {
		return LEFT + 8;
	}

	private static int sliderRight() {
		return LEFT + WIDTH - 8;
	}

	@Override
	protected boolean clicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.clicked(event, doubleClick)) return true;
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || event.x() < LEFT || event.x() >= LEFT + WIDTH || event.y() < FIRST_ROW || event.y() >= rowsBottom()) return false;
		// Nothing would change in the world, so a click must not change what is saved for other servers either.
		if (fog.lockedBy() != null) return true;
		Setting<?> setting = settings.get((int) (event.y() - FIRST_ROW) / ROW);
		switch (setting) {
			case Setting.Bool b -> b.toggle();
			case Setting.Choice<?> c -> c.cycle(1);
			case Setting.Num n -> {
				dragging = n;
				slide(event.x());
			}
		}
		changed(setting);
		return true;
	}

	private void slide(double x) {
		dragging.setFraction((x - sliderLeft()) / (sliderRight() - sliderLeft()));
	}

	@Override
	protected boolean dragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging == null) return super.dragged(event, dx, dy);
		slide(event.x());
		return true;
	}

	@Override
	protected boolean released(MouseButtonEvent event) {
		dragging = null;
		return super.released(event);
	}

	@Override
	public void removed() {
		PneumonoClient.save();
	}
}
