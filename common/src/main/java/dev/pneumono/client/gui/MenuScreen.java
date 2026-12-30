package dev.pneumono.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.Benchmark;
import dev.pneumono.client.Modules;
import dev.pneumono.client.OwnKeys;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.ZoomState;
import dev.pneumono.client.platform.ClientScreen;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.platform.Game;
import dev.pneumono.client.visual.Capes;
import dev.pneumono.core.Module;
import dev.pneumono.core.Search;
import dev.pneumono.core.Setting;
import dev.pneumono.core.Snapshot;
import dev.pneumono.core.Theme;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Every feature as a stone tile that glows while it is on. Click a tile to switch it. Its description shows while the mouse
 * is on it, and its settings open with a right click or its dots.
 */
public final class MenuScreen extends ClientScreen {
	private enum Tab {
		FAVORITES("Favorites", List.of()), HUD("HUD", TileGroup.HUD), GAME("Game", TileGroup.GAME), SPEED("Boost", TileGroup.SPEED), PVP("PvP", TileGroup.PVP);

		private final String label;
		private final List<TileGroup> groups;

		Tab(String label, List<TileGroup> groups) {
			this.label = label;
			this.groups = groups;
		}
	}

	/** The dots open the settings. They are null for a feature without any. */
	private record Tile(Module module, Button button, Button dots, int row) {}

	/** Tiles next to each other. The title is null if they go on with the group above them. */
	private record TileRow(String title, List<Module> modules) {}

	private static final int COLUMNS = 4;
	private static final int GAP = 4;
	private static final int PAD = 10;
	private static final int HEADER = 30;
	private static final int TILE_HEIGHT = 66;
	/** Where two rows of the others have no room. */
	private static final int SMALL_TILE_HEIGHT = 58;
	/** The title of a group. */
	private static final int TITLE = 12;
	private static final int HINT = 30;
	private static final int FOOTER = 26;
	/** Less where the tabs need the room. */
	private static final int SEARCH = 100;
	private static final int DOTS = 12;
	private static final int SETTING_ROW = 17;
	/** A second click this soon after the page changed was meant for what was there before. */
	static final long DOUBLE_CLICK = 400_000_000L;
	private static final String PICK = "Press the key you want. Escape for no key";
	private static final String UNDO = " You can undo it until you quit the game.";
	private static final String HELP = "Click to switch. Right-click for settings.";

	/** The settings on the first one are not there to measure the game without the client. */
	private static final List<Tab> TABS = PneumonoClient.BASELINE ? List.of(Tab.HUD, Tab.GAME, Tab.SPEED, Tab.PVP) : List.of(Tab.values());
	/** Stays the same the next time the menu opens. */
	private static Tab tab = TABS.getFirst();
	/** What "All off" and "Reset all" changed, the newest first. */
	private static final Deque<Snapshot> UNDOS = new ArrayDeque<>();

	/** The tiles of the open tab, or the ones found, also those that are not scrolled into view. */
	private List<TileRow> tileRows = List.of();
	private final List<Tile> tiles = new ArrayList<>();
	private final List<Button> tileButtons = new ArrayList<>();
	private final List<Button> tabs = new ArrayList<>();
	private final List<Button> footer = new ArrayList<>();
	/** For the keyboard: the switch of the feature whose settings are open, and one for each row of settings on screen. */
	private KeyStop powerStop;
	private final List<KeyStop> rowStops = new ArrayList<>();
	private EditBox search;
	/** Where the last tab ends. */
	private int tabsRight;
	/** What the empty search box says. */
	private String searchHint = "";
	private final FavoritesPage favorites = new FavoritesPage(this);
	/** Whether this is the first thing that a new player sees. */
	private boolean welcome;
	/** Rows of tiles on screen. */
	private int rows;
	private int tileHeight;
	/** The height of the tiles or settings, and of the favorites. The first of the three is the one that shows now. */
	private int body;
	private int tilesBody;
	private int favoritesBody;
	/** The module whose settings are open, or null for the tiles. */
	private Module open;
	/** The first row of tiles or settings on screen. */
	private int firstRow;
	/** Where the tiles were scrolled to before the settings opened. */
	private int tilesRow;
	private Setting.Num dragging;
	private long pageChanged = System.nanoTime() - DOUBLE_CLICK;
	/** Whether the key that was picked for the zoom is still down. It must not search as well. */
	private boolean picking;
	/** The key of the open feature while the player picks another one, or null. */
	private KeyMapping waitingFor;
	/** A held key repeats. Only its first press may switch something. */
	private int heldKey = -1;
	private String message = "";
	/** The key that opened the menu repeats while held, so it may close the menu only after it was let go. */
	private boolean keyReleased;
	/** The hint while nothing is chosen. */
	private String idleHelp = HELP;
	/** The same for the favorites. Built when they are placed. */
	private String favoritesHelp = "";
	/** The feature that was described last, so that its text is not built again for each frame. */
	private Module described;
	private String describedLock;
	private String description = "";
	private String wrapped = "";
	private List<String> wrappedLines = List.of();

	public MenuScreen(Screen parent) {
		super(Component.literal(PneumonoClient.NAME), parent);
		keyReleased = !PneumonoClient.MENU_KEY.isDown();
	}

	/** The favorites, for a new install. What is on them is what everyone would look for first. */
	public static MenuScreen welcome(Screen parent) {
		tab = TABS.getFirst();
		MenuScreen menu = new MenuScreen(parent);
		menu.welcome = true;
		return menu;
	}

	/** Whether the favorites show, and not tiles that were searched or settings. */
	private boolean favorites() {
		return open == null && tab == Tab.FAVORITES && (search == null || search.getValue().isBlank());
	}

	private int panelWidth() {
		return Math.min(width - 16, 396);
	}

	private int panelHeight() {
		return HEADER + body + HINT + FOOTER;
	}

	private int left() {
		return (width - panelWidth()) / 2;
	}

	private int right() {
		return left() + panelWidth();
	}

	/** The same for every tab, so that they stay under the mouse. */
	private int top() {
		return Math.max(0, (height - HEADER - Math.max(tilesBody, favoritesBody) - HINT - FOOTER) / 2);
	}

	private int searchLeft() {
		return Math.max(right() - PAD - SEARCH, tabsRight + 4);
	}

	private int bodyTop() {
		return top() + HEADER;
	}

	private int settingRows() {
		return body / SETTING_ROW;
	}

	private int footerTop() {
		return bodyTop() + body + HINT;
	}

	@Override
	protected void build() {
		int room = height - HEADER - HINT - FOOTER;
		tileHeight = room >= 2 * (TITLE + TILE_HEIGHT + GAP) - GAP ? TILE_HEIGHT : SMALL_TILE_HEIGHT;
		// Each of them can have a title.
		int row = TITLE + tileHeight + GAP;
		rows = room >= 3 * row - GAP ? 3 : 2;
		body = tilesBody = rows * row - GAP;
		favorites.layOut(left() + PAD, right() - PAD);
		favoritesBody = PneumonoClient.BASELINE ? 0 : Math.min(favorites.lines(), room / FavoritesPage.ROW) * FavoritesPage.ROW;
		described = null;
		// The panel may have another width now.
		wrapped = "";
		wrappedLines = List.of();
		tabs.clear();
		Modules.SHADERS.sync();
		if (open == null) initTiles();
		else initSettings(open);
	}

	private void initTiles() {
		int x = left() + PAD - 7;
		for (Tab t : TABS) {
			int w = font.width(t.label) + 14;
			Button button = Button.builder(Component.literal(t.label), b -> {
				tab = t;
				firstRow = 0;
				search.setValue("");
				rebuildWidgets();
			}).bounds(x, top() + 7, w, 17).build();
			tabs.add(addRenderableWidget(button));
			x += w + 2;
		}
		tabsRight = x - 2;
		searchHint = font.width("Type to search") <= right() - PAD - searchLeft() - 14 ? "Type to search" : "Search";
		String query = search == null ? "" : search.getValue();
		search = new EditBox(font, searchLeft() + 5, top() + 12, right() - PAD - searchLeft() - 10, 10, Component.literal("Search"));
		search.setBordered(false);
		search.setTextColor(Theme.current().text);
		search.setTextShadow(false);
		search.setValue(query);
		search.setResponder(text -> {
			firstRow = 0;
			placeTiles();
		});
		addRenderableWidget(search);
		placeTiles();
	}

	/** The buttons of the open tab, or while searching, of any tab where they match. */
	private void tileFooter() {
		Action move = new Action("Move things", "edit hud editor layout position drag", () -> Game.setScreen(new HudEditorScreen(this)));
		Action presets = new Action("Presets", "share friend code layout", () -> Game.setScreen(new HudPresetScreen(this)));
		Action theme = new Action("Theme", "color colour dark light mode", () -> openSettings(Modules.LOOK));
		Action tune = new Action("Auto-tune", "more fps boost low-end mode graphics", () -> Game.setScreen(new TuneScreen(this)));
		Action benchmark = new Action("Benchmark", "more fps test framerate", this::startBenchmark);
		Action allOff = new Action("All off", "disable everything", () -> changeAll(m -> {
			// A part without a tile could not be switched on again. Server lock only keeps the player within the rules.
			if (m.hasTile() && m != Modules.SERVER_LOCK) m.enabled.set(false);
		}));
		Action resetAll = new Action("Reset all", "default restore", () -> changeAll(m -> {
			m.enabled.reset();
			Snapshot.reset(m);
		}));
		if (PneumonoClient.BASELINE) {
			footer(List.of(benchmark), List.of());
			return;
		}
		// Found by the same words as what it takes back, so it is there right after a click on one of those.
		Action undo = new Action("Undo", allOff.label + " " + allOff.words + " " + resetAll.label + " " + resetAll.words, () -> {
			UNDOS.pop().restore();
			changePage();
		});
		List<Action> everything = UNDOS.isEmpty() ? List.of(allOff, resetAll) : List.of(undo, allOff, resetAll);
		if (!search.getValue().isBlank()) {
			footer(found(List.of(move, presets, theme, tune, benchmark)), found(everything));
			return;
		}
		switch (tab) {
			case FAVORITES -> footer(List.of(tune, move), List.of(new Action("Done", "", this::onClose)));
			case HUD, PVP -> footer(List.of(move, presets), List.of());
			case GAME -> footer(List.of(theme), everything);
			case SPEED -> footer(List.of(tune, benchmark), List.of());
		}
	}

	private List<Action> found(List<Action> actions) {
		return actions.stream().filter(a -> Search.matches(a.label + " " + a.words, search.getValue())).toList();
	}

	private void changeAll(Consumer<Module> change) {
		Snapshot done = Snapshot.of(Modules.ALL, () -> Modules.ALL.forEach(change));
		if (!done.isEmpty()) UNDOS.push(done);
		changePage();
	}

	private void changePage() {
		pageChanged = System.nanoTime();
		dragging = null;
		waitingFor = null;
		rebuildWidgets();
	}

	private void initSettings(Module m) {
		if (search != null) Game.typing(search, false);
		addRenderableWidget(Button.builder(Component.literal("< Back"), b -> onClose()).bounds(left() + PAD, top() + 7, 44, 17).build());
		powerStop = addRenderableWidget(new KeyStop(switchLeft(), top() + 10, 22, 11, () -> m.name + (m.on() ? ": On" : ": Off"), event -> {
			if (!event.isSelection() && !(m.enabled.get() ? event.isLeft() : event.isRight())) return false;
			toggle(m);
			return true;
		}));
		rowStops.clear();
		for (int i = 0; i < settingRows(); i++) {
			int row = i;
			// Which setting this is changes while the player scrolls, and some settings only show while others are on.
			rowStops.add(addRenderableWidget(KeyStop.of(left() + PAD, bodyTop() + i * SETTING_ROW, panelWidth() - 2 * PAD, SETTING_ROW,
					() -> m.shownSettings().get(firstRow + row), event -> KeyStop.change(m.shownSettings().get(firstRow + row), event))));
		}
		placeRows();
		List<Action> actions = new ArrayList<>();
		if (m == Modules.FOG && minecraft.level != null) actions.add(new Action("Edit in world", "", () -> Game.setScreen(new FogEditorScreen(this))));
		if (m.category == Module.Category.HUD || m == Modules.SPRINT_TOGGLE) actions.add(new Action("Move things", "", () -> Game.setScreen(new HudEditorScreen(this))));
		KeyMapping key = keyOf(m);
		if (key != null) actions.add(new Action("Key: " + (key.isUnbound() ? "none" : key.getTranslatedKeyMessage().getString()), "", () -> {
			waitingFor = key;
			message = PICK;
		}));
		footer(PneumonoClient.BASELINE ? List.of() : actions, List.of(new Action("Reset", "", () -> Snapshot.reset(m))));
	}

	/** The key that belongs to a feature and that the player can pick in its settings, or null. */
	private static KeyMapping keyOf(Module m) {
		return m == Modules.AUTO_CLICKER ? PneumonoClient.AUTO_CLICK_KEY : m == Modules.FREELOOK ? PneumonoClient.FREELOOK_KEY : m == Modules.FREECAM ? PneumonoClient.FREECAM_KEY : null;
	}

	private void bindOpen(InputConstants.Key key) {
		if (!key.equals(InputConstants.UNKNOWN) && key.equals(Game.boundKey(PneumonoClient.MENU_KEY))) {
			message = "That key opens this menu. Pick another one";
			return;
		}
		waitingFor.setKey(key);
		KeyMapping.resetMapping();
		minecraft.options.save();
		message = "";
		described = null;
		// Its button says which key it is.
		changePage();
	}

	/** Tab only stops at rows that have a setting. */
	private void placeRows() {
		int settings = open.shownSettings().size();
		firstRow = Math.clamp(firstRow, 0, lastRow());
		for (int i = 0; i < rowStops.size(); i++) rowStops.get(i).active = firstRow + i < settings;
	}

	/** The words are for the search, next to the label. */
	private record Action(String label, String words, Runnable run) {}

	/** Buttons that change a lot at once go on the right, away from where the mouse often is. */
	private void footer(List<Action> left, List<Action> right) {
		footer.forEach(this::removeWidget);
		footer.clear();
		int x = left() + PAD;
		for (Action action : left) x = footerButton(action, x);
		x = right() - PAD + GAP;
		for (Action action : right) x -= font.width(action.label) + 16 + GAP;
		for (Action action : right) x = footerButton(action, x);
	}

	private int footerButton(Action action, int x) {
		int w = font.width(action.label) + 16;
		footer.add(addRenderableWidget(Button.builder(Component.literal(action.label), b -> action.run.run()).bounds(x, footerTop(), w, 18).build()));
		return x + w + GAP;
	}

	private List<TileRow> findRows() {
		String query = search.getValue();
		List<TileRow> found = new ArrayList<>();
		if (!query.isBlank()) addRows(found, null, Search.find(Modules.TILES, query, Icons::words));
		else for (TileGroup group : tab.groups) addRows(found, group.title(), group.modules());
		return found;
	}

	private static void addRows(List<TileRow> rows, String title, List<Module> modules) {
		for (int i = 0; i < modules.size(); i += COLUMNS) rows.add(new TileRow(i == 0 ? title : null, modules.subList(i, Math.min(i + COLUMNS, modules.size()))));
	}

	/** Puts a button under every tile that is on screen. The search box stays, so it keeps the cursor. */
	private void placeTiles() {
		tileButtons.forEach(this::removeWidget);
		tileButtons.clear();
		tiles.clear();
		favorites.leave();
		favorites.stops().forEach(this::removeWidget);
		if (favorites()) {
			body = favoritesBody;
			tileRows = List.of();
			firstRow = Math.clamp(firstRow, 0, lastRow());
			placeFavorites();
			favoritesHelp = favoritesHelp();
			favorites.stops().forEach(this::addRenderableWidget);
			tileFooter();
			return;
		}
		body = tilesBody;
		tileRows = findRows();
		firstRow = Math.clamp(firstRow, 0, lastRow());
		idleHelp = HELP + (lastRow() > 0 ? " Scroll for more." : "") + (menuKeyTypes() ? " Escape closes the menu." : "");
		int inner = panelWidth() - 2 * PAD + GAP, y = bodyTop();
		for (int row = firstRow; row < Math.min(tileRows.size(), firstRow + rows); row++) {
			TileRow tileRow = tileRows.get(row);
			if (tileRow.title != null) y += TITLE;
			for (int column = 0; column < tileRow.modules.size(); column++) {
				int x = left() + PAD + inner * column / COLUMNS;
				addTile(tileRow.modules.get(column), row, x, y, left() + PAD + inner * (column + 1) / COLUMNS - GAP - x);
			}
			y += tileHeight + GAP;
		}
		tileFooter();
	}

	private void addTile(Module m, int row, int x, int y, int w) {
		Button button = Button.builder(Component.literal(m.name), b -> toggle(m))
				.createNarration(text -> Component.literal(m.name + (m.on() ? ", on. " : ", off. ") + describe(m))).bounds(x, y, w, tileHeight).build();
		tileButtons.add(addRenderableWidget(button));
		Button dots = null;
		if (hasSettings(m)) {
			// After its tile, so that Tab goes there second. clicked() gives it the mouse first.
			dots = Button.builder(Component.literal(m.name + " settings"), b -> openSettings(m)).bounds(x + w - DOTS, y, DOTS, DOTS).build();
			tileButtons.add(addRenderableWidget(dots));
		}
		tiles.add(new Tile(m, button, dots, row));
	}

	private void placeFavorites() {
		favorites.place(bodyTop(), favoritesBody / FavoritesPage.ROW, firstRow);
	}

	private int lastRow() {
		if (favorites()) return Math.max(0, favorites.lines() - favoritesBody / FavoritesPage.ROW);
		return Math.max(0, open == null ? tileRows.size() - rows : open.shownSettings().size() - settingRows());
	}

	/**
	 * A server's rules decide about a locked feature, so a click must not change what the player picked for other servers. In
	 * baseline mode the menu is only there for the benchmark.
	 */
	void toggle(Module m) {
		if (m.lockedBy() != null || PneumonoClient.BASELINE) return;
		m.enabled.toggle();
		message = m == Modules.SHADERS ? Modules.SHADERS.sync() : "";
	}

	private static boolean hasSettings(Module m) {
		return !m.settings().isEmpty() || m == Modules.SHADERS && Modules.SHADERS.loaded();
	}

	void openSettings(Module m) {
		if (m == Modules.SHADERS) {
			Game.setScreen(Modules.SHADERS.screen(this));
			return;
		}
		if (open == null) tilesRow = firstRow;
		open = m;
		firstRow = 0;
		changePage();
	}

	private void startBenchmark() {
		Game.setScreen(null);
		String problem = Benchmark.start(minecraft);
		if (problem != null) {
			message = problem;
			Game.setScreen(this);
		}
	}

	@Override
	protected boolean drawBackground(Draw draw) {
		return Backdrop.draw(draw);
	}

	@Override
	protected void drawUnder(Draw draw, int mouseX, int mouseY) {
		Theme theme = Theme.current();
		draw.fill(left() - 1, top() - 1, right() + 1, top() + panelHeight() + 1, theme.hover);
		draw.fill(left(), top(), right(), top() + panelHeight(), theme.panel);
		if (open != null) return;
		draw.fill(searchLeft(), top() + 7, right() - PAD, top() + 24, Theme.mix(theme.panel, theme.hover, 0.6));
		draw.fill(searchLeft(), top() + 23, right() - PAD, top() + 24, !search.getValue().isBlank() ? theme.accent : theme.dim);
	}

	@Override
	protected void drawOver(Draw draw, int mouseX, int mouseY) {
		Theme theme = Theme.current();
		if (open == null) drawTiles(draw, theme, mouseX, mouseY);
		else drawSettings(draw, theme, open, mouseX, mouseY);
		if (!message.isEmpty()) Backdrop.banner(draw, message, width / 2, bodyTop() + body + 8);
	}

	private void drawTiles(Draw draw, Theme theme, int mouseX, int mouseY) {
		boolean searching = !search.getValue().isBlank();
		for (int i = 0; i < tabs.size(); i++) {
			Button b = tabs.get(i);
			boolean chosen = !searching && TABS.get(i) == tab;
			draw.fill(b.getX(), b.getY(), b.getX() + b.getWidth(), b.getY() + b.getHeight(), theme.panel);
			int color = ThemedButtons.byKeyboard(b) ? theme.text : chosen ? theme.accent : b.isMouseOver(mouseX, mouseY) ? theme.text : theme.dim;
			draw.plainText(TABS.get(i).label, b.getX() + 7, b.getY() + 4, color);
			if (chosen) draw.fill(b.getX() + 7, b.getY() + 15, b.getX() + b.getWidth() - 7, b.getY() + 16, theme.accent);
		}
		// Not the box's own hint, because that one has a shadow, which smears on the light theme. Leaves room for the cursor.
		if (!searching) draw.plainText(searchHint, searchLeft() + 12, top() + 12, theme.dim);
		if (favorites()) {
			String help = favorites.draw(draw, theme, mouseX, mouseY);
			scrollBar(draw, theme, favorites.lines(), favoritesBody / FavoritesPage.ROW);
			if (help == null) help = footerHelp(mouseX, mouseY);
			drawHint(draw, help != null ? help : favoritesHelp, theme);
			return;
		}
		int titleTop = bodyTop();
		for (int row = firstRow; row < Math.min(tileRows.size(), firstRow + rows); row++) {
			String title = tileRows.get(row).title;
			if (title != null) {
				draw.plainText(title, left() + PAD, titleTop + 1, theme.dim);
				titleTop += TITLE;
			}
			titleTop += tileHeight + GAP;
		}
		Module chosen = null;
		boolean overTile = tiles.stream().anyMatch(t -> t.button.isMouseOver(mouseX, mouseY));
		for (int i = 0; i < tiles.size(); i++) {
			Tile tile = tiles.get(i);
			boolean hover = tile.button.isMouseOver(mouseX, mouseY);
			boolean dotsChosen = tile.dots != null && ThemedButtons.byKeyboard(tile.dots);
			boolean lit = hover || dotsChosen || ThemedButtons.byKeyboard(tile.button) || searching && i == 0 && !overTile;
			drawTile(draw, theme, tile, lit, dotsChosen || tile.dots != null && tile.dots.isMouseOver(mouseX, mouseY));
			if (hover || chosen == null && lit) chosen = tile.module;
		}
		if (tiles.isEmpty()) Backdrop.centered(draw, footer.isEmpty() ? "Nothing found" : "See the buttons below", width / 2, bodyTop() + body / 2 - 4, theme.dim);
		scrollBar(draw, theme, tileRows.size(), rows);
		String help = footerHelp(mouseX, mouseY);
		if (help == null) help = chosen != null ? description(chosen) : tiles.isEmpty() ? "" : idleHelp;
		drawHint(draw, help, theme);
	}

	private String favoritesHelp() {
		String scroll = lastRow() > 0 ? " Scroll for more." : "";
		if (!welcome) return "What most players change. Right-click a client mod for its settings." + scroll;
		KeyMapping key = PneumonoClient.MENU_KEY;
		return "Welcome! Set what you like and press Done." + scroll + (key.isUnbound() ? "" : " " + key.getTranslatedKeyMessage().getString() + " brings you back here while you play.");
	}

	/** What the button under the mouse or chosen with Tab does, or null when there is nothing to explain. */
	private String footerHelp(int mouseX, int mouseY) {
		for (Button b : footer) {
			if (!b.isMouseOver(mouseX, mouseY) && !ThemedButtons.byKeyboard(b)) continue;
			switch (b.getMessage().getString()) {
				case "All off" -> {
					return "Turns off every feature on every tab except Server lock." + UNDO;
				}
				case "Reset all" -> {
					return "Puts every feature, setting and HUD position back to how it came." + UNDO;
				}
				case "Auto-tune" -> {
					return "Looks at this PC and suggests which video settings to turn down for more FPS.";
				}
				case "Move things" -> {
					return "Drag the boxes on your screen to where you want them.";
				}
				default -> {}
			}
		}
		return null;
	}

	private void drawTile(Draw draw, Theme theme, Tile tile, boolean lit, boolean onDots) {
		Module m = tile.module;
		int x = tile.button.getX();
		int y = tile.button.getY();
		int w = tile.button.getWidth();
		int bottom = y + tileHeight;
		boolean on = m.on();
		int stone = Theme.mix(theme.panel, theme.hover, lit ? 1 : 0.5);
		// The frame is what the stone leaves free. A thin line on top can end up under the stone, because the game sorts by rounded sizes.
		int edge = lit ? 1 : 0;
		int floor = bottom - (on ? 2 : edge);
		if (lit || on) draw.fill(x, y, x + w, bottom, on ? theme.accent : theme.dim);
		draw.fill(x + edge, y + edge, x + w - edge, floor, stone);
		if (on) {
			// Heat rising from the bottom edge.
			for (int step = 0; step < 8; step++) {
				draw.fill(x + edge, bottom - 5 * (8 - step), x + w - edge, Math.min(floor, bottom - 5 * (7 - step)), Theme.mix(stone, theme.lavaCool, 0.05 * (step + 1)));
			}
		}
		int main = on ? theme.accent : theme.dim;
		if (m.lockedBy() != null) drawLock(draw, x + 5, y + 4, theme.text);
		String label = Icons.label(m);
		int space = label.indexOf(' ');
		boolean twoLines = space > 0 && draw.textWidth(label) > w - 4;
		int cell = tileHeight == TILE_HEIGHT ? 3 : 2;
		Icons.draw(draw, m, x + (w - Icons.SIZE * cell) / 2, y + (twoLines ? 4 : 7), cell, main, Theme.mix(stone, on ? theme.text : theme.dim, on ? 0.75 : 0.5));
		if (twoLines) drawLabel(draw, label.substring(0, space), x, w, bottom - 22, on ? theme.text : theme.dim);
		drawLabel(draw, twoLines ? label.substring(space + 1) : label, x, w, bottom - (twoLines ? 12 : 15), on ? theme.text : theme.dim);
		if (tile.dots == null) return;
		int dots = onDots ? theme.accent : lit ? theme.text : Theme.mix(stone, theme.dim, 0.6);
		for (int i = 0; i < 3; i++) draw.fill(x + w - 9 + 3 * i - 1, y + 4, x + w - 8 + 3 * i, y + 6, dots);
	}

	static void drawLock(Draw draw, int x, int y, int color) {
		draw.fill(x + 1, y, x + 5, y + 1, color);
		draw.fill(x + 1, y + 1, x + 2, y + 3, color);
		draw.fill(x + 4, y + 1, x + 5, y + 3, color);
		draw.fill(x, y + 3, x + 6, y + 8, color);
	}

	private void drawLabel(Draw draw, String text, int x, int w, int y, int color) {
		String fitted = fit(text, w - 2);
		draw.plainText(fitted, x + (w - draw.textWidth(fitted)) / 2, y, color);
	}

	private void drawSettings(Draw draw, Theme theme, Module m, int mouseX, int mouseY) {
		draw.plainText(m.name, left() + PAD + 54, top() + 12, theme.text);
		if (powerStop.chosen()) draw.outline(switchLeft() - 2, top() + 8, 26, 15, theme.text);
		drawSwitch(draw, theme, m.on(), switchLeft(), top() + 10);
		if (m == Modules.CROSSHAIR) Modules.CROSSHAIR.drawPreview(draw, switchLeft() - 30, top() + HEADER / 2);
		List<Setting<?>> settings = m.shownSettings();
		String hint = description(m);
		placeRows();
		boolean byKeyboard = rowStops.stream().anyMatch(KeyStop::chosen);
		for (int i = 0; i < Math.min(settingRows(), settings.size() - firstRow); i++) {
			int y = bodyTop() + i * SETTING_ROW;
			boolean hover = byKeyboard ? rowStops.get(i).chosen() : mouseX >= left() + PAD && mouseX < right() - PAD && mouseY >= y && mouseY < y + SETTING_ROW;
			Setting<?> s = settings.get(firstRow + i);
			drawSetting(draw, theme, s, y, hover);
			if (!hover) continue;
			if (font.width(s.name) > nameWidth(s)) hint = s.name;
			if (s instanceof Setting.Choice<?> c && c.get() instanceof Theme) {
				for (Theme t : Theme.values()) if (byKeyboard ? t == c.get() : overSwatch(t, mouseX)) hint = t.name().charAt(0) + t.name().substring(1).toLowerCase(Locale.ROOT);
			}
		}
		if (m == Modules.CAPES) drawCapes(draw, theme, mouseX, mouseY);
		scrollBar(draw, theme, settings.size(), settingRows());
		drawHint(draw, hint, theme);
	}

	private void drawSetting(Draw draw, Theme theme, Setting<?> s, int y, boolean hover) {
		if (hover) draw.fill(left() + PAD, y, right() - PAD, y + SETTING_ROW, Theme.mix(theme.panel, theme.hover, 0.6));
		draw.plainText(fit(s.name, nameWidth(s)), left() + PAD + 4, y + 5, theme.text);
		int valueRight = right() - PAD - 4;
		switch (s) {
			case Setting.Bool b -> drawSwitch(draw, theme, b.get(), switchLeft(), y + 3);
			case Setting.Choice<?> c when c.get() instanceof Theme chosen -> {
				for (Theme t : Theme.values()) {
					int x = swatchLeft(t.ordinal());
					if (t == chosen) draw.fill(x - 2, y + 1, x + 15, y + 16, theme.text);
					draw.fill(x - 1, y + 2, x + 14, y + 15, t.panel);
					draw.fill(x + 3, y + 6, x + 10, y + 11, t.accent);
				}
			}
			case Setting.Choice<?> c -> {
				String value = c.display();
				draw.plainText("<", sliderLeft(), y + 5, theme.dim);
				draw.plainText(">", valueRight - 5, y + 5, theme.dim);
				draw.plainText(value, (sliderLeft() + valueRight - draw.textWidth(value)) / 2, y + 5, theme.accent);
			}
			case Setting.Num n -> {
				String value = n.display();
				draw.plainText(value, valueRight - draw.textWidth(value), y + 5, theme.accent);
				int x = sliderLeft() + (int) (n.fraction() * (sliderRight() - sliderLeft()));
				draw.fill(sliderLeft(), y + 8, sliderRight(), y + 10, theme.dim);
				draw.fill(sliderLeft(), y + 8, x, y + 10, theme.accent);
				draw.fill(x - 2, y + 4, x + 2, y + 14, theme.text);
			}
		}
	}

	/** Every cape next to each other, because a name does not say what it looks like. */
	private void drawCapes(Draw draw, Theme theme, int mouseX, int mouseY) {
		int cell = capeCell();
		for (Capes.Design design : Capes.Design.values()) {
			int x = capeLeft(design.ordinal()), w = capeLeft(design.ordinal() + 1) - GAP - x;
			boolean chosen = design == Modules.CAPES.design.get(), hover = capeAt(mouseX, mouseY) == design;
			if (chosen || hover) draw.fill(x, capesTop(), x + w, capesTop() + capesHeight(), chosen ? theme.accent : theme.dim);
			draw.fill(x + 1, capesTop() + 1, x + w - 1, capesTop() + capesHeight() - 1, Theme.mix(theme.panel, theme.hover, hover ? 1 : 0.5));
			Modules.CAPES.drawPreview(draw, design, x + (w - 10 * cell) / 2, capesTop() + 5, cell);
			drawLabel(draw, design.label, x, w, capesTop() + capesHeight() - 12, chosen ? theme.text : theme.dim);
		}
	}

	private int capesTop() {
		return bodyTop() + Modules.CAPES.shownSettings().size() * SETTING_ROW + 6;
	}

	/** Real cells of the picture, so that every one of them is as big as the others. */
	private int capeCell() {
		return Math.min((bodyTop() + body - capesTop() - 22) / 16, (panelWidth() - 2 * PAD) / Capes.Design.values().length / 12);
	}

	private int capesHeight() {
		return 16 * capeCell() + 22;
	}

	private int capeLeft(int i) {
		return left() + PAD + (panelWidth() - 2 * PAD + GAP) * i / Capes.Design.values().length;
	}

	private Capes.Design capeAt(double x, double y) {
		if (y < capesTop() || y >= capesTop() + capesHeight()) return null;
		for (Capes.Design design : Capes.Design.values()) if (x >= capeLeft(design.ordinal()) && x < capeLeft(design.ordinal() + 1) - GAP) return design;
		return null;
	}

	private int nameWidth(Setting<?> s) {
		return (s instanceof Setting.Bool ? switchLeft() : sliderLeft()) - left() - PAD - 10;
	}

	private boolean overSwatch(Theme t, double x) {
		return x >= swatchLeft(t.ordinal()) - 2 && x < swatchLeft(t.ordinal()) + 16;
	}

	static void drawSwitch(Draw draw, Theme theme, boolean on, int x, int y) {
		draw.fill(x, y, x + 22, y + 11, on ? theme.accent : Theme.mix(theme.panel, theme.dim, 0.35));
		int knob = on ? x + 12 : x + 1;
		draw.fill(knob, y + 1, knob + 9, y + 10, on ? theme.text : theme.dim);
	}

	private void scrollBar(Draw draw, Theme theme, int rows, int visible) {
		if (rows <= visible) return;
		int x = right() - 6;
		draw.fill(x, bodyTop(), x + 2, bodyTop() + body, theme.hover);
		draw.fill(x, bodyTop() + body * firstRow / rows, x + 2, bodyTop() + body * (firstRow + visible) / rows, theme.dim);
	}

	String description(Module m) {
		String lock = m == Modules.SPRINT_TOGGLE ? Modules.SPRINT_TOGGLE.alwaysLockedBy() : m.lockedBy();
		if (m != described || !Objects.equals(lock, describedLock)) {
			described = m;
			describedLock = lock;
			description = describe(m);
		}
		return description;
	}

	private static String describe(Module m) {
		if (PneumonoClient.BASELINE) return "The game was started in baseline mode, to measure it without the client's features";
		if (m.lockedBy() != null) return m.name + " is off while you are on " + m.lockedBy() + ", because of its rules. Server lock can be turned off";
		if (m == Modules.FULLBRIGHT && Modules.SHADERS.running()) return "Lights up dark areas, but little or nothing while shaders are on. Some servers do not allow it";
		if (m == Modules.SPRINT_TOGGLE && Modules.SPRINT_TOGGLE.alwaysLockedBy() != null) return "Always sprint is off while you are on " + Modules.SPRINT_TOGGLE.alwaysLockedBy() + ", because of its rules. The sprint key still toggles";
		if (m == Modules.FREELOOK || m == Modules.FREECAM) return withKey(m, keyOf(m));
		if (m == Modules.AUTO_CLICKER) {
			KeyMapping key = PneumonoClient.AUTO_CLICK_KEY, other = OwnKeys.takenBy(key);
			if (other != null) return OwnKeys.taken(key, other) + ". To use the auto clicker, pick another key in its settings";
			return m.description + ". " + (key.isUnbound() ? "Pick a key for it in its settings" : key.getTranslatedKeyMessage().getString() + " starts and stops it") + ". Many servers do not allow this";
		}
		if (m != Modules.ZOOM) return m.description;
		if (PneumonoClient.ZOOM_KEY.isUnbound()) return "Has no key yet. Pick one on the Favorites tab";
		String key = PneumonoClient.ZOOM_KEY.getTranslatedKeyMessage().getString();
		if (ZoomState.takenBy() == null) return "Hold " + key + " to look closer";
		return "Another mod already zooms with " + key + ". To use this zoom, give one of them another key in the game's Controls";
	}

	private static String withKey(Module m, KeyMapping key) {
		return (key.isUnbound() ? "Has no key yet, see its settings. " : key.getTranslatedKeyMessage().getString() + ": ") + m.description;
	}

	/** One or two quiet lines. Wrapped once for each text and size, not for each frame. */
	private void drawHint(Draw draw, String text, Theme theme) {
		if (!message.isEmpty()) return;
		if (!wrapped.equals(text)) {
			wrapped = text;
			int max = panelWidth() - 2 * PAD;
			String first = font.plainSubstrByWidth(text, max);
			if (first.length() < text.length()) {
				int space = first.lastIndexOf(' ');
				if (space > 0) first = first.substring(0, space);
				wrappedLines = List.of(first, fit(text.substring(first.length()).strip(), max));
			} else {
				wrappedLines = List.of(text);
			}
		}
		for (int i = 0; i < wrappedLines.size(); i++) draw.plainText(wrappedLines.get(i), left() + PAD, bodyTop() + body + 6 + 10 * i, theme.dim);
	}

	private String fit(String text, int max) {
		if (font.width(text) <= max) return text;
		return font.plainSubstrByWidth(text, max - font.width("...")) + "...";
	}

	private int switchLeft() {
		return right() - PAD - 26;
	}

	private int sliderLeft() {
		return right() - PAD - 130;
	}

	private int sliderRight() {
		return right() - PAD - 36;
	}

	private int swatchLeft(int i) {
		return right() - PAD - 4 - 18 * (Theme.values().length - i) + 4;
	}

	@Override
	protected boolean clicked(MouseButtonEvent event, boolean doubleClick) {
		message = "";
		// The menu key can be a mouse button. The left and right ones are needed in here.
		if (PneumonoClient.MENU_KEY.matchesMouse(event) && event.button() != InputConstants.MOUSE_BUTTON_LEFT && event.button() != InputConstants.MOUSE_BUTTON_RIGHT) {
			open = null;
			onClose();
			return true;
		}
		if (System.nanoTime() - pageChanged < DOUBLE_CLICK) return true;
		if (waitingFor != null) {
			if (event.button() == InputConstants.MOUSE_BUTTON_LEFT || event.button() == InputConstants.MOUSE_BUTTON_RIGHT) waitingFor = null;
			else bindOpen(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			return true;
		}
		if (favorites.waiting()) {
			// Clicking is needed to play, so these two only stop waiting.
			if (event.button() == InputConstants.MOUSE_BUTTON_LEFT || event.button() == InputConstants.MOUSE_BUTTON_RIGHT) favorites.leave();
			else bindZoom(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			return true;
		}
		if (open == null) {
			for (Tile tile : tiles) {
				if (tile.dots == null || !tile.button.isMouseOver(event.x(), event.y())) continue;
				if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
					openSettings(tile.module);
					return true;
				}
				if (tile.dots.isMouseOver(event.x(), event.y())) return tile.dots.mouseClicked(event, doubleClick);
			}
		}
		if (super.clicked(event, doubleClick)) {
			// A clicked tile would keep the keyboard, and Space would switch it back.
			if (open == null && Game.screen() == this) setFocused(search);
			return true;
		}
		if (open == null && event.x() >= searchLeft() && event.x() < right() - PAD && event.y() >= top() + 7 && event.y() < bodyTop() - 6) {
			setFocused(search);
			return true;
		}
		if (favorites()) return favorites.clicked(event);
		if (open == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT || event.x() < left() + PAD || event.x() >= right() - PAD) return false;
		if (event.y() >= top() && event.y() < bodyTop()) {
			if (event.x() < switchLeft() - 4) return false;
			toggle(open);
			return true;
		}
		if (open == Modules.CAPES && capeAt(event.x(), event.y()) != null) {
			Modules.CAPES.design.set(capeAt(event.x(), event.y()));
			// Who picks a cape wants to wear it.
			Modules.CAPES.enabled.set(true);
			return true;
		}
		int row = (int) Math.floor((event.y() - bodyTop()) / SETTING_ROW);
		if (row < 0 || row >= settingRows() || firstRow + row >= open.shownSettings().size()) return false;
		switch (open.shownSettings().get(firstRow + row)) {
			case Setting.Bool b -> b.toggle();
			case Setting.Choice<?> c when c.get() instanceof Theme -> {
				for (Theme t : Theme.values()) {
					if (overSwatch(t, event.x())) Modules.LOOK.theme.set(t);
				}
			}
			case Setting.Choice<?> c -> c.cycle(event.x() >= sliderLeft() - 4 && event.x() < (sliderLeft() + right() - PAD) / 2.0 ? -1 : 1);
			case Setting.Num n -> {
				if (event.x() < sliderLeft() - 4) return true;
				dragging = n;
				slide(event.x());
			}
		}
		return true;
	}

	private void bindZoom(InputConstants.Key key) {
		message = favorites.bind(key);
		described = null;
	}

	private void slide(double x) {
		dragging.setFraction((x - sliderLeft()) / (sliderRight() - sliderLeft()));
	}

	@Override
	protected boolean dragged(MouseButtonEvent event, double dx, double dy) {
		if (favorites.dragged(event.x())) return true;
		if (dragging == null) return super.dragged(event, dx, dy);
		slide(event.x());
		return true;
	}

	@Override
	protected boolean released(MouseButtonEvent event) {
		dragging = null;
		favorites.released();
		if (PneumonoClient.MENU_KEY.matchesMouse(event)) keyReleased = true;
		return super.released(event);
	}

	@Override
	protected boolean scrolled(double x, double y, double scrollX, double scrollY) {
		int next = Math.clamp(firstRow - (int) Math.signum(scrollY), 0, lastRow());
		if (next == firstRow) return true;
		firstRow = next;
		if (favorites()) placeFavorites();
		else if (open == null) placeTiles();
		return true;
	}

	/** The game only sends typed characters while a text box is chosen, so the search box is, from the start. */
	@Override
	protected void setInitialFocus() {
		if (open == null) setFocused(search);
		else super.setInitialFocus();
	}

	/** The player can type at any time, also after going to a tile with Tab. */
	@Override
	public void setFocused(GuiEventListener listener) {
		super.setFocused(listener);
		if (favorites()) {
			firstRow = favorites.firstFor(listener);
			placeFavorites();
		}
		if (open == null && search != null && listener != search) Game.typing(search, true);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (picking) return true;
		if (waitingFor != null || favorites.waiting()) {
			// Enter can start this, and repeats while it is held.
			if (heldKey == event.key()) return true;
			heldKey = event.key();
			picking = true;
			InputConstants.Key key = event.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(event);
			if (waitingFor != null) bindOpen(key);
			else bindZoom(key);
			return true;
		}
		boolean typing = open == null && getFocused() == search;
		boolean presses = event.isConfirmation() || event.isSelection() && !typing;
		if (presses && heldKey == event.key()) return true;
		if (presses) heldKey = event.key();
		if (typing && event.isConfirmation()) {
			if (!search.getValue().isBlank() && !tiles.isEmpty()) toggle(tiles.getFirst().module);
			return true;
		}
		if (PneumonoClient.MENU_KEY.matches(event) && !(open == null && menuKeyTypes())) {
			if (!keyReleased) return true;
			open = null;
			onClose();
			return true;
		}
		if (scrolledByKey(event)) return true;
		boolean outside = !inList(getFocused());
		boolean done = super.keyPressed(event);
		if (event.isCycleFocus() && outside && inList(getFocused())) enterList(!event.hasShiftDown());
		return done;
	}

	/** Whether this is one of the tiles or settings, and not a button around them. */
	private boolean inList(GuiEventListener focused) {
		return open == null ? tileButtons.contains(focused) : rowStops.contains(focused);
	}

	/** Tab comes in at the start of the whole list and Shift with Tab at its end, wherever it was scrolled to. */
	private void enterList(boolean atStart) {
		int row = atStart ? 0 : lastRow();
		if (firstRow == row) return;
		firstRow = row;
		if (open == null) {
			placeTiles();
			setFocused(atStart ? tileButtons.getFirst() : tileButtons.getLast());
		}
		triggerImmediateNarration(true);
	}

	/** The arrow keys go straight up and down, so they would jump over a row that has no tile in this column. */
	private boolean toShorterRow(int way) {
		Tile from = tiles.stream().filter(t -> getFocused() == t.button || t.dots != null && getFocused() == t.dots).findFirst().orElse(null);
		if (from == null) return false;
		List<Tile> there = tiles.stream().filter(t -> t.row == from.row + way).toList();
		long column = tiles.stream().filter(t -> t.row == from.row && t.button.getX() < from.button.getX()).count();
		if (there.isEmpty() || column < there.size()) return false;
		setFocused(there.getLast().button);
		triggerImmediateNarration(true);
		return true;
	}

	/** Tab and the arrow keys only know what is on screen. At the first and the last row of it, this scrolls on to the next one. */
	private boolean scrolledByKey(KeyEvent event) {
		boolean tab = event.isCycleFocus();
		int way = event.isDown() || tab && !event.hasShiftDown() ? 1 : event.isUp() || tab ? -1 : 0;
		if (way == 0) return false;
		if (!tab && toShorterRow(way)) return true;
		if (firstRow + way < 0 || firstRow + way > lastRow()) return false;
		if (open != null) {
			if (getFocused() != rowStops.get(way > 0 ? settingRows() - 1 : 0)) return false;
			// The stop stays where it is, and the next setting comes to it.
			firstRow += way;
			triggerImmediateNarration(true);
			return true;
		}
		int at = -1;
		for (int i = 0; i < tiles.size(); i++) if (getFocused() == tiles.get(i).button || tiles.get(i).dots != null && getFocused() == tiles.get(i).dots) at = i;
		if (at < 0) return false;
		boolean leaves = tab ? getFocused() == (way > 0 ? tileButtons.getLast() : tileButtons.getFirst()) : tiles.get(at).row == (way > 0 ? firstRow + rows - 1 : firstRow);
		if (!leaves) return false;
		int next = tiles.get(at).row + way, column = 0;
		while (at > column && tiles.get(at - column - 1).row == tiles.get(at).row) column++;
		firstRow += way;
		placeTiles();
		List<Tile> there = tiles.stream().filter(t -> t.row == next).toList();
		Tile tile = tab ? way > 0 ? there.getFirst() : there.getLast() : there.get(Math.min(column, there.size() - 1));
		setFocused(tab && way < 0 && tile.dots != null ? tile.dots : tile.button);
		triggerImmediateNarration(true);
		return true;
	}

	/** The menu key can be set to a letter, digit or sign. On the tiles it types then, and Escape closes the menu. Their names are one character long, unlike the numbers of keys, which differ by version. */
	private static boolean menuKeyTypes() {
		return PneumonoClient.MENU_KEY.getTranslatedKeyMessage().getString().length() == 1;
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (PneumonoClient.MENU_KEY.matches(event)) keyReleased = true;
		if (event.key() == heldKey) {
			heldKey = -1;
			picking = false;
		}
		return super.keyReleased(event);
	}

	/** Typing on the tiles searches, whatever was chosen with Tab. A menu key that is still held does not type. */
	@Override
	public boolean charTyped(CharacterEvent event) {
		if (open != null) return super.charTyped(event);
		if (!keyReleased || picking) return true;
		if (getFocused() != search) {
			if (event.codepoint() == ' ') return true;
			setFocused(search);
		}
		return super.charTyped(event);
	}

	/** Leaves the settings first, then the menu. */
	@Override
	public void onClose() {
		if (open == null) {
			super.onClose();
			return;
		}
		Module left = open;
		open = null;
		firstRow = tilesRow;
		changePage();
		if (!minecraft.getLastInputType().isKeyboard()) return;
		for (Tile tile : tiles) if (tile.module == left) setFocused(tile.dots != null ? tile.dots : tile.button);
	}

	@Override
	public void removed() {
		setFocused(null);
		if (search != null) Game.typing(search, false);
		// The next screen gets its release.
		heldKey = -1;
		picking = false;
		waitingFor = null;
		favorites.leave();
		PneumonoClient.save();
	}
}
