package dev.pneumono.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.Module;
import dev.pneumono.core.Theme;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * What nearly everyone changes on a new install, on one page: Minecraft's own settings and the features of the client, with a
 * line between them. In a narrow window the two are below each other. What most players want is on top, and what is alike is
 * together.
 */
final class FavoritesPage {
	static final int ROW = 14;
	/** From here on, two columns have room for a name and a slider each. */
	private static final int TWO_COLUMNS = 340;
	private static final int BETWEEN = 17;
	private static final int CONTROL = 88;
	private static final int VALUE = 38;
	private static final int SWITCH = 22;
	private static final int DOTS = 12;
	private static final int UNLIMITED = Options.UNLIMITED_FRAMERATE_CUTOFF;

	/** One line with a name on the left and something to change it on the right. */
	private abstract static class Row {
		final String name;
		private int line;
		private int left;
		int right;
		private KeyStop stop;

		Row(String name) {
			this.name = name;
		}

		abstract String help();

		/** What it is set to, for the narrator. */
		abstract String value();

		abstract void draw(Draw draw, Theme theme, int y, boolean lit, int mouseX);

		abstract void click(double x);

		/** False if this key does nothing here. */
		abstract boolean key(KeyEvent event);
	}

	/** Rows that belong together, with a line above them that says what they are. */
	private static final class Group {
		final String title;
		final List<Row> rows;
		private int line;

		Group(String title, Row... rows) {
			this.title = title;
			this.rows = List.of(rows);
		}
	}

	private final MenuScreen menu;
	private final Options options = Minecraft.getInstance().options;
	private final List<List<Group>> columns;
	private final List<Row> rows;
	private final List<KeyStop> stops;
	private int left;
	private int right;
	private int top;
	private int visible;
	private int first;
	private int lines;
	private Slider dragging;
	/** Whether the next key becomes the one for the zoom. */
	private boolean waiting;
	/** Whether something of Minecraft's was changed, which it only saves when it is told to. */
	private boolean changed;

	FavoritesPage(MenuScreen menu) {
		this.menu = menu;
		columns = List.of(
				List.of(
						new Group("Minecraft",
								new Slider("Max FPS", "The most frames per second. No limit is the fastest", options.framerateLimit(), 10, UNLIMITED, 10, fps -> fps >= UNLIMITED ? "No limit" : Math.round(fps) + ""),
								new Slider("FOV", "How wide you see", options.fov(), 30, 110, 1, fov -> Math.round(fov) + ""),
								new Percent("FOV effects", "How much sprinting, speed and bows change the FOV", options.fovEffectScale(), 1),
								new Percent("Damage tilt", "How much the camera shakes when you get hurt", options.damageTiltStrength(), 1),
								new Percent("Sensitivity", "How fast the mouse turns the camera", options.sensitivity(), 2),
								new Percent("Music", "How loud the music is", options.getSoundSourceOptionInstance(SoundSource.MUSIC), 1)),
						new Group("On or off",
								new Toggle("VSync", "Shows only whole frames, but limits FPS to your monitor and adds input delay", options.enableVsync()),
								new Toggle("View bobbing", "Moves the camera up and down while you walk", options.bobView()),
								new Mod(Modules.SPRINT_TOGGLE)),
						new Group("More",
								new Choice("GUI scale", "How big Minecraft's menus, hotbar and chat are. The client's own menus keep their size", options.guiScale()::get, scale -> scale == 0 ? "Auto" : scale + "", this::stepGuiScale),
								new Choice("Particles", "How many particles Minecraft shows: all, decreased or minimal", () -> options.particles().get().ordinal(), amount -> options.particles().get().caption().getString(), by -> step(options.particles(), by)),
								new Link("Key binds", "Opens Minecraft's own key binds", () -> new KeyBindsScreen(menu, options)),
								new Link("Resource packs", "Opens Minecraft's own list of resource packs", this::packs))),
				List.of(
						new Group("Client mods", new Mod(Modules.FULLBRIGHT), new Mod(hud("fps")), new Mod(hud("ping")), new Mod(Modules.NO_FOG), new ZoomKey()),
						new Group("On your screen", Stream.of(hud("coordinates"), Modules.ARMOR, hud("effects"), Modules.SATURATION, hud("keystrokes"), hud("cps"), Modules.CROSSHAIR).filter(Module::hasTile).map(Mod::new).toArray(Row[]::new)),
						new Group("Looks", new Mod(Modules.LOW_FIRE), new Mod(Modules.BLOCK_OUTLINE))));
		rows = columns.stream().flatMap(List::stream).flatMap(group -> group.rows.stream()).toList();
		for (Row row : rows) row.stop = new KeyStop(0, 0, 0, ROW, () -> row.name + ": " + row.value(), row::key);
		stops = rows.stream().map(row -> row.stop).toList();
	}

	private static Module hud(String id) {
		return Modules.HUD.stream().filter(m -> m.id.equals(id)).findFirst().orElseThrow();
	}

	/** Gives every row its line. Call {@link #place} next. */
	void layOut(int left, int right) {
		this.left = left;
		this.right = right;
		boolean two = right - left >= TWO_COLUMNS;
		int width = two ? (right - left - BETWEEN) / 2 : right - left, line = 0;
		lines = 0;
		for (int i = 0; i < columns.size(); i++) {
			if (two) line = 0;
			int x = two ? left + i * (width + BETWEEN) : left;
			for (Group group : columns.get(i)) {
				group.line = line++;
				for (Row row : group.rows) {
					row.line = line++;
					row.left = x;
					row.right = x + width;
				}
			}
			lines = Math.max(lines, line);
		}
	}

	int lines() {
		return lines;
	}

	/** Puts this many lines on the screen, starting with this one. */
	void place(int top, int visible, int first) {
		this.top = top;
		this.visible = visible;
		this.first = first;
		for (Row row : rows) {
			row.stop.setX(row.left);
			row.stop.setY(y(row.line));
			row.stop.setWidth(row.right - row.left);
		}
	}

	/** For the keyboard, one for each row, also for those that are not scrolled into view. */
	List<KeyStop> stops() {
		return stops;
	}

	/** The first line to show so that this can be seen. */
	int firstFor(GuiEventListener focused) {
		for (List<Group> column : columns) {
			for (Group group : column) {
				for (Row row : group.rows) {
					if (row.stop != focused) continue;
					// Going up to the first row of a group brings its title as well.
					int from = row == group.rows.getFirst() ? group.line : row.line;
					return Math.clamp(first, row.line - visible + 1, from);
				}
			}
		}
		return first;
	}

	private int y(int line) {
		return top + (line - first) * ROW;
	}

	private boolean shows(int line) {
		return line >= first && line < first + visible;
	}

	/** Returns what the row under the mouse or chosen with the keyboard does, or null. */
	String draw(Draw draw, Theme theme, int mouseX, int mouseY) {
		Row chosen = null;
		for (Row row : rows) if (row.stop.chosen()) chosen = row;
		Row lit = chosen != null ? chosen : at(mouseX, mouseY);
		for (List<Group> column : columns) {
			for (Group group : column) {
				if (shows(group.line)) draw.plainText(group.title, group.rows.getFirst().left + 4, y(group.line) + (group == column.getFirst() ? 2 : 5), group == column.getFirst() ? theme.accent : theme.dim);
			}
		}
		for (Row row : rows) {
			if (!shows(row.line)) continue;
			int y = y(row.line);
			if (row == lit) draw.fill(row.left, y, row.right, y + ROW, Theme.mix(theme.panel, theme.hover, 0.6));
			draw.plainText(row.name, row.left + 4, y + 3, theme.text);
			row.draw(draw, theme, y, row == lit, mouseX);
		}
		Group second = columns.get(1).getFirst();
		int middle = second.rows.getFirst().left;
		int line = Theme.mix(theme.panel, theme.dim, 0.5);
		if (middle > left) draw.fill(middle - BETWEEN / 2 - 1, top + 2, middle - BETWEEN / 2, top + visible * ROW - 2, line);
		else if (shows(second.line)) draw.fill(left, y(second.line), right, y(second.line) + 1, line);
		return waiting ? "Press the key to zoom with. Escape for no key" : lit == null ? null : lit.help();
	}

	private Row at(double x, double y) {
		int line = first + (int) Math.floor((y - top) / ROW);
		if (!shows(line)) return null;
		for (Row row : rows) if (row.line == line && x >= row.left && x < row.right) return row;
		return null;
	}

	boolean clicked(MouseButtonEvent event) {
		Row row = at(event.x(), event.y());
		if (row == null) return false;
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && settings(row) != null) menu.openSettings(settings(row));
		else if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) row.click(event.x());
		return true;
	}

	private static Module settings(Row row) {
		return row instanceof Mod mod ? mod.dots ? mod.module : null : row instanceof ZoomKey ? Modules.ZOOM : null;
	}

	boolean dragged(double x) {
		if (dragging == null) return false;
		dragging.slide(x);
		return true;
	}

	void released() {
		dragging = null;
	}

	/** Whether the next key or mouse button belongs to {@link #bind}. */
	boolean waiting() {
		return waiting;
	}

	/** Takes this key for the zoom. Returns what is wrong with it, or nothing. */
	String bind(InputConstants.Key key) {
		if (!key.equals(InputConstants.UNKNOWN) && key.equals(Game.boundKey(PneumonoClient.MENU_KEY))) return "That key opens this menu. Pick another one";
		waiting = false;
		PneumonoClient.ZOOM_KEY.setKey(key);
		KeyMapping.resetMapping();
		if (!key.equals(InputConstants.UNKNOWN)) Modules.ZOOM.enabled.set(true);
		changed = true;
		return "";
	}

	/** The menu closes or shows something else. */
	void leave() {
		waiting = false;
		dragging = null;
		if (!changed) return;
		changed = false;
		options.save();
	}

	private <T> void set(OptionInstance<T> option, T value) {
		option.set(value);
		changed = true;
	}

	private <E extends Enum<E>> void step(OptionInstance<E> option, int by) {
		E[] all = option.get().getDeclaringClass().getEnumConstants();
		set(option, all[Math.floorMod(option.get().ordinal() + by, all.length)]);
	}

	/** Has the game lay out this screen again, which must be the last thing that happens. */
	private void stepGuiScale(int by) {
		int most = options.guiScale().values() instanceof OptionInstance.ClampingLazyMaxIntRange range ? range.maxInclusive() : 4;
		set(options.guiScale(), Math.floorMod(options.guiScale().get() + by, most + 1));
	}

	private Screen packs() {
		Minecraft minecraft = Minecraft.getInstance();
		return new PackSelectionScreen(minecraft.getResourcePackRepository(), packs -> {
			options.updateResourcePacks(packs);
			Game.setScreen(menu);
		}, minecraft.getResourcePackDirectory(), Component.translatable("resourcePack.title"));
	}

	private final class Toggle extends Row {
		private final String help;
		private final OptionInstance<Boolean> option;

		Toggle(String name, String help, OptionInstance<Boolean> option) {
			super(name);
			this.help = help;
			this.option = option;
		}

		@Override String help() {
			return help;
		}

		@Override String value() {
			return option.get() ? "On" : "Off";
		}

		@Override void draw(Draw draw, Theme theme, int y, boolean lit, int mouseX) {
			MenuScreen.drawSwitch(draw, theme, option.get(), right - 4 - SWITCH, y + 1);
		}

		@Override void click(double x) {
			set(option, !option.get());
		}

		@Override boolean key(KeyEvent event) {
			if (!event.isSelection() && !(option.get() ? event.isLeft() : event.isRight())) return false;
			click(0);
			return true;
		}
	}

	private static final class Choice extends Row {
		private final String help;
		private final IntSupplier get;
		private final IntFunction<String> show;
		private final IntConsumer step;
		/** The text for this value, so that it is not built again for each frame. */
		private int shown;
		private String text;

		Choice(String name, String help, IntSupplier get, IntFunction<String> show, IntConsumer step) {
			super(name);
			this.help = help;
			this.get = get;
			this.show = show;
			this.step = step;
		}

		@Override String help() {
			return help;
		}

		@Override String value() {
			int now = get.getAsInt();
			if (text == null || now != shown) {
				shown = now;
				text = show.apply(now);
			}
			return text;
		}

		@Override void draw(Draw draw, Theme theme, int y, boolean lit, int mouseX) {
			int from = right - CONTROL, to = right - 4;
			String value = value();
			draw.plainText("<", from, y + 3, theme.dim);
			draw.plainText(">", to - 5, y + 3, theme.dim);
			draw.plainText(value, (from + to - draw.textWidth(value)) / 2, y + 3, theme.accent);
		}

		@Override void click(double x) {
			step.accept(x >= right - CONTROL - 4 && x < right - CONTROL / 2.0 ? -1 : 1);
		}

		@Override boolean key(KeyEvent event) {
			if (!event.isLeft() && !event.isRight() && !event.isSelection()) return false;
			step.accept(event.isLeft() ? -1 : 1);
			return true;
		}
	}

	/** A number that Minecraft keeps as a whole one. */
	private class Slider extends Row {
		private final String help;
		private final Supplier<Double> get;
		private final Consumer<Double> set;
		private final double min;
		private final double max;
		private final double step;
		private final DoubleFunction<String> show;
		/** The text for this value, so that it is not built again for each frame. */
		private double shown;
		private String text;

		Slider(String name, String help, OptionInstance<Integer> option, double min, double max, double step, DoubleFunction<String> show) {
			this(name, help, () -> (double) option.get(), value -> FavoritesPage.this.set(option, (int) Math.round(value)), min, max, step, show);
		}

		Slider(String name, String help, Supplier<Double> get, Consumer<Double> set, double min, double max, double step, DoubleFunction<String> show) {
			super(name);
			this.help = help;
			this.get = get;
			this.set = set;
			this.min = min;
			this.max = max;
			this.step = step;
			this.show = show;
		}

		@Override String help() {
			return help;
		}

		@Override String value() {
			double now = get.get();
			if (text == null || now != shown) {
				shown = now;
				text = show.apply(now);
			}
			return text;
		}

		private int from() {
			return right - CONTROL;
		}

		private int to() {
			return right - 4 - VALUE;
		}

		@Override void draw(Draw draw, Theme theme, int y, boolean lit, int mouseX) {
			String value = value();
			draw.plainText(value, right - 4 - draw.textWidth(value), y + 3, theme.accent);
			int x = from() + (int) (Math.clamp((get.get() - min) / (max - min), 0.0, 1.0) * (to() - from()));
			draw.fill(from(), y + 6, to(), y + 8, theme.dim);
			draw.fill(from(), y + 6, x, y + 8, theme.accent);
			draw.fill(x - 2, y + 2, x + 2, y + 12, theme.text);
		}

		@Override void click(double x) {
			if (x < from() - 4) return;
			dragging = this;
			slide(x);
		}

		private void slide(double x) {
			change(min + Math.clamp((x - from()) / (to() - from()), 0.0, 1.0) * (max - min));
		}

		private void change(double value) {
			double next = Math.clamp(min + Math.round((value - min) / step) * step, min, max);
			if (next != get.get()) set.accept(next);
		}

		@Override boolean key(KeyEvent event) {
			if (!event.isLeft() && !event.isRight()) return false;
			change(get.get() + (event.isLeft() ? -step : step));
			return true;
		}
	}

	/** A number that Minecraft keeps between 0 and 1, and shows as up to this many hundred percent. */
	private final class Percent extends Slider {
		Percent(String name, String help, OptionInstance<Double> option, int hundreds) {
			super(name, help, () -> option.get() * 100 * hundreds, value -> FavoritesPage.this.set(option, value / 100 / hundreds), 0, 100 * hundreds, 1,
					value -> Math.round(value) == 0 && hundreds == 1 ? "Off" : Math.round(value) + "%");
		}
	}

	private final class Link extends Row {
		private static final String OPEN = "Open";
		private final String help;
		private final Supplier<Screen> screen;

		Link(String name, String help, Supplier<Screen> screen) {
			super(name);
			this.help = help;
			this.screen = screen;
		}

		@Override String help() {
			return help;
		}

		@Override String value() {
			return OPEN;
		}

		@Override void draw(Draw draw, Theme theme, int y, boolean lit, int mouseX) {
			button(draw, theme, right, y, lit, OPEN);
		}

		@Override void click(double x) {
			Game.setScreen(screen.get());
		}

		@Override boolean key(KeyEvent event) {
			if (!event.isSelection()) return false;
			click(0);
			return true;
		}
	}

	private static void button(Draw draw, Theme theme, int right, int y, boolean lit, String label) {
		int left = right - CONTROL;
		draw.fill(left, y + 1, right - 4, y + ROW - 1, lit ? theme.accent : theme.hover);
		int width = Math.min(draw.textWidth(label), CONTROL - 8);
		draw.clip(left + 2, y, right - 6, y + ROW);
		draw.plainText(label, left + (CONTROL - 4 - width) / 2, y + 3, lit ? theme.onAccent : theme.text);
		draw.unclip();
	}

	/** A feature of the client, with the same dots and right click as on its tile. */
	private final class Mod extends Row {
		private final Module module;
		/** Whether there are dots that open settings. */
		private final boolean dots;

		Mod(Module module) {
			super(Icons.label(module));
			this.module = module;
			dots = MenuScreen.hasSettings(module);
		}

		@Override String help() {
			return menu.description(module);
		}

		@Override String value() {
			return module.on() ? "On" : "Off";
		}

		private int dots() {
			return right - 4 - SWITCH - 4 - DOTS;
		}

		@Override void draw(Draw draw, Theme theme, int y, boolean lit, int mouseX) {
			MenuScreen.drawSwitch(draw, theme, module.on(), right - 4 - SWITCH, y + 1);
			if (module.lockedBy() != null) MenuScreen.drawLock(draw, dots() - 10, y + 3, theme.text);
			if (!dots) return;
			boolean over = lit && mouseX >= dots() - 2 && mouseX < right - 4 - SWITCH - 2;
			for (int i = 0; i < 3; i++) draw.fill(dots() + 2 + 3 * i, y + 6, dots() + 3 + 3 * i, y + 8, over ? theme.accent : lit ? theme.text : theme.dim);
		}

		@Override void click(double x) {
			if (dots && x >= dots() - 2 && x < right - 4 - SWITCH - 2) menu.openSettings(module);
			else menu.toggle(module);
		}

		@Override boolean key(KeyEvent event) {
			if (!event.isSelection() && !(module.enabled.get() ? event.isLeft() : event.isRight())) return false;
			menu.toggle(module);
			return true;
		}
	}

	private final class ZoomKey extends Row {
		ZoomKey() {
			super("Zoom key");
		}

		@Override String help() {
			return menu.description(Modules.ZOOM);
		}

		@Override String value() {
			if (waiting) return "> ? <";
			return PneumonoClient.ZOOM_KEY.isUnbound() ? "Not set" : PneumonoClient.ZOOM_KEY.getTranslatedKeyMessage().getString();
		}

		@Override void draw(Draw draw, Theme theme, int y, boolean lit, int mouseX) {
			button(draw, theme, right, y, lit || waiting, value());
		}

		@Override void click(double x) {
			waiting = true;
		}

		@Override boolean key(KeyEvent event) {
			if (!event.isSelection()) return false;
			waiting = true;
			return true;
		}
	}
}
