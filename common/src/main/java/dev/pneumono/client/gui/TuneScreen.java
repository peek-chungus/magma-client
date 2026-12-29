package dev.pneumono.client.gui;

import dev.pneumono.client.platform.ClientScreen;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.tune.AutoTune;
import dev.pneumono.core.Theme;
import dev.pneumono.core.tune.Hardware;
import dev.pneumono.core.tune.Tuner;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/**
 * Says in a few words what suits this PC, with the full list behind a button. Undo has its own corner, with and without the
 * list, so that a double click on another button cannot press it.
 */
public final class TuneScreen extends ClientScreen {
	private static final int ROW = 12;
	/** Height of the window without the list. */
	private static final int SMALL = 108;
	/** The same with the buttons below each other. */
	private static final int NARROW = 113;
	private static final int BUTTON_ROW = 22;
	/** The width of the three buttons beside each other. */
	private static final int BUTTONS = 304;

	private final Tuner.Pick pick;
	private final String gpu;
	private final String rest;
	private final String reasons;
	private final String suggested;
	private boolean details;
	private String heading = "";
	private String gpuLine = "";
	private String restLine = "";
	private String reasonsLine = "";
	private List<AutoTune.Line> lines = List.of();
	private double scroll;

	public TuneScreen(Screen parent) {
		this(parent, AutoTune.readHardware());
	}

	/** For a given PC, so that tests do not depend on the one they run on. */
	public TuneScreen(Screen parent, Hardware pc) {
		super(Component.literal("Auto-tune"), parent);
		pick = Tuner.pick(pc);
		gpu = pc.gpu();
		rest = pc.graphicsApi() + ", " + pc.threads() + " threads, " + (pc.ramMb() == 0 ? "" : gb(pc.ramMb()) + " GB memory, ") + gb(pc.gameMemoryMb()) + " GB for Minecraft";
		suggested = "Suits this PC: " + pick.level().label + " settings";
		reasons = String.join(", and ", pick.reasons()) + ".";
	}

	private static String gb(int mb) {
		return String.format(Locale.ROOT, "%.0f", Math.max(1, mb / 1024.0));
	}

	private int left() {
		return Math.max(8, width / 2 - 170);
	}

	private int right() {
		return Math.min(width - 8, width / 2 + 170);
	}

	/** "Force Unicode Font" in a small window leaves so little room that the buttons are below each other, with fewer words and no list. */
	private boolean narrow() {
		return right() - left() < BUTTONS;
	}

	private boolean details() {
		return details && !narrow();
	}

	private int top() {
		return details() ? 5 : Math.max(5, (height - (narrow() ? NARROW : SMALL)) / 2);
	}

	/** Where the text under the card's name starts. The other hardware sits above it while the list is open. */
	private int textTop() {
		return top() + (details() ? 46 : 36);
	}

	private int listTop() {
		return textTop() + 40;
	}

	private int buttonTop() {
		return details() ? height - 28 : top() + (narrow() ? NARROW : SMALL) - 25;
	}

	private int bottom() {
		return buttonTop() - 6;
	}

	@Override
	protected void build() {
		boolean tuned = AutoTune.tuned();
		boolean lowEnd = AutoTune.lowEnd();
		boolean changed = tuned || lowEnd;
		lines = changed ? AutoTune.changed() : AutoTune.planned(pick.level());
		String count = lines.size() + (lines.size() == 1 ? " setting" : " settings");
		if (lowEnd) heading = "Low-end mode turned down " + count + ".";
		else if (tuned) heading = "Auto-tune turned down " + count + ".";
		else if (lines.isEmpty()) heading = "Your settings already suit it.";
		else heading = "It would turn down " + count + ".";
		clampScroll();
		gpuLine = fit(gpu);
		restLine = fit(rest);
		reasonsLine = fit(reasons);

		int y = buttonTop();
		boolean narrow = narrow(), list = details();
		int full = right() - left();
		button("Low-end mode: " + (lowEnd ? "On" : "Off"), left(), narrow ? y - BUTTON_ROW : y, narrow ? full : 108, 20, () -> AutoTune.setLowEnd(!lowEnd));
		if (!changed && !lines.isEmpty()) {
			button("Use these settings", narrow ? left() : left() + 112, narrow ? y - 2 * BUTTON_ROW : y, narrow ? full : 108, 20, () -> AutoTune.tune(pick.level()));
		}
		int close = narrow ? full : 80;
		addRenderableWidget(Button.builder(Component.literal(changed || lines.isEmpty() ? "Done" : "Not now"), b -> onClose()).bounds(right() - close, y, close, 20).build());
		if (!narrow) button(list ? "Hide details" : "Details", right() - 72, top() + 4, 72, 16, () -> details = !details);
		if (changed) button("Undo everything", list ? right() - 172 : right() - 96, list || narrow ? top() + 4 : textTop() + 20, 96, 16, AutoTune::undoAll);
	}

	private void button(String label, int x, int y, int width, int height, Runnable action) {
		addRenderableWidget(Button.builder(Component.literal(label), b -> {
			action.run();
			scroll = 0;
			rebuildWidgets();
		}).bounds(x, y, width, height).build());
	}

	/** The HUD would show around the window and through its text. */
	@Override
	public boolean hidesHud() {
		return true;
	}

	@Override
	protected boolean drawBackground(Draw draw) {
		return Backdrop.draw(draw);
	}

	@Override
	protected void drawUnder(Draw draw, int mouseX, int mouseY) {
		Backdrop.window(draw, left() - 6, top(), right() + 6, buttonTop() + 25);
	}

	@Override
	protected void drawOver(Draw draw, int mouseX, int mouseY) {
		Theme theme = Theme.current();
		draw.plainText("Auto-tune", left(), top() + 8, theme.accent);
		if (narrow()) {
			draw.plainText(suggested, left(), top() + 23, theme.accent);
			draw.plainText(heading, left(), top() + 33, theme.text);
			return;
		}
		draw.plainText(gpuLine, left(), top() + 22, theme.text);
		if (details) draw.plainText(restLine, left(), top() + 33, theme.dim);
		draw.plainText(suggested, left(), textTop(), theme.accent);
		draw.plainText(reasonsLine, left(), textTop() + 11, theme.dim);
		draw.plainText(heading, left(), textTop() + 24, theme.text);
		if (!details) return;
		draw.clip(left(), listTop(), right(), bottom());
		int y = listTop() - (int) scroll;
		for (AutoTune.Line line : lines) {
			draw.fill(left(), y, right(), y + ROW - 1, Theme.mix(theme.panel, theme.hover, 0.45));
			draw.plainText(line.name(), left() + 4, y + 2, theme.text);
			draw.plainText(line.after(), right() - 4 - draw.textWidth(line.after()), y + 2, theme.text);
			draw.plainText(line.before(), left() + 170, y + 2, theme.dim);
			y += ROW;
		}
		draw.unclip();
		if (maxScroll() == 0) return;
		int track = bottom() - listTop();
		int bar = track * track / (lines.size() * ROW);
		int at = listTop() + (int) (scroll / maxScroll() * (track - bar));
		draw.fill(right() + 2, at, right() + 4, at + bar, theme.accent);
	}

	private int maxScroll() {
		return Math.max(0, lines.size() * ROW - (bottom() - listTop()));
	}

	private void clampScroll() {
		scroll = Math.clamp(scroll, 0.0, (double) maxScroll());
	}

	private String fit(String text) {
		int max = right() - left();
		return font.width(text) <= max ? text : font.plainSubstrByWidth(text, max - font.width("...")) + "...";
	}

	@Override
	protected boolean scrolled(double x, double y, double scrollX, double scrollY) {
		scroll -= scrollY * ROW;
		clampScroll();
		return true;
	}
}
