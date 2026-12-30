package dev.pneumono.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.Modules;
import dev.pneumono.client.OwnKeys;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.platform.Game;
import dev.pneumono.client.platform.TitleBase;
import dev.pneumono.core.Theme;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The client's title screen. The name has 45 letters, so it is stacked by the word parts it is built from. The buttons are
 * the game's own, moved into a grid, so everything they check (bans, demo mode, the multiplayer warning) still applies.
 */
public final class ClientTitleScreen extends TitleBase {
	private static final String[] WORD = {"Pneumono", "ultra", "microscopic", "silico", "volcano", "coniosis"};
	private static final int VOLCANO = 4;
	private static final String REALMS = "menu.online";
	private static final List<String> FIRST = List.of("menu.singleplayer", "menu.multiplayer", REALMS);
	private static final List<String> LAST = List.of("menu.options", "menu.quit");
	private static final int LINE = 9;
	/** Next to the buttons, which stay at the game's GUI scale. */
	private static final int BIGGEST_WORD = 3;
	private static final int COLUMN = 98;
	private static final int SWATCH = 8;
	private static final int FOOTER = 14;

	/** The buttons under the name, in their order. */
	private final List<Button> grid = new ArrayList<>();
	private Button realms;
	private int left;
	private int wordTop;
	private int wordScale;
	private int laidOut;
	private int swatchLeft;
	private final long opened = System.nanoTime();

	/** Swaps in this screen for the game's own title screen, and back when the feature is off. Leaves other screens alone. */
	public static Screen swap(Screen screen) {
		if (screen == null) return null;
		boolean on = Modules.LOOK.on();
		if (on && plain(screen)) return new ClientTitleScreen();
		if (!on && screen instanceof ClientTitleScreen) return new TitleScreen();
		return screen;
	}

	/** The game's own title screen, or one that a mod shows instead and that is no different, as Force Close Loading Screen does. */
	private static boolean plain(Screen screen) {
		Class<?> type = screen.getClass();
		return type == TitleScreen.class || type.getSuperclass() == TitleScreen.class && type.getDeclaredMethods().length == 0;
	}

	/**
	 * The game's own title screen gets a way to the settings too, or turning this one off could not be undone from there. So
	 * does the pause menu, for players who do not know the key.
	 */
	public static void addSettingsButton(Screen screen) {
		if (plain(screen)) Game.addWidget(screen, settingsButton(screen).bounds(4, 4, COLUMN, 20).build());
		else if (screen instanceof PauseScreen pause && pause.showsPauseMenu()) addAboveLast(pause);
	}

	/** Takes the place of the button that leaves the world and moves that one down, so it stays the last. */
	private static void addAboveLast(PauseScreen screen) {
		Button last = null;
		for (GuiEventListener child : screen.children()) {
			// Other mods put small buttons lower down, such as Essential under the player's picture.
			if (child instanceof Button button && button.getWidth() >= COLUMN && (last == null || button.getY() > last.getY())) last = button;
		}
		if (last == null || last.getBottom() + 4 + last.getHeight() > screen.height) return;
		Button.Builder settings = settingsButton(screen).bounds(last.getX(), last.getY(), last.getWidth(), last.getHeight());
		KeyMapping key = PneumonoClient.MENU_KEY, other = OwnKeys.takenBy(key);
		if (other != null) settings.tooltip(Tooltip.create(Component.literal(OwnKeys.taken(key, other) + ". To open these with a key, pick another one in the game's Controls")));
		else if (!key.isUnbound()) settings.tooltip(Tooltip.create(Component.empty().append(key.getTranslatedKeyMessage()).append(" opens them while you play")));
		Game.addWidget(screen, settings.build());
		last.setY(last.getBottom() + 4);
		// The Tab key would still get there before the new one.
		last.setTabOrderGroup(1);
	}

	private static Button.Builder settingsButton(Screen parent) {
		return Button.builder(Component.literal("Client settings"), b -> Game.setScreen(new MenuScreen(parent)));
	}

	@Override
	protected void init() {
		super.init();
		// FancyMenu has the game's logo, splash text and version drawn by widgets, right over the name and version of this screen.
		for (GuiEventListener child : List.copyOf(children())) if (child.getClass().getName().startsWith("de.keksuccino.fancymenu.")) removeWidget(child);
		addRenderableWidget(settingsButton(this).build());
		layOut();
	}

	private static String key(Button button) {
		return button.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
	}

	private static int rank(Button button) {
		String key = key(button);
		if (FIRST.contains(key)) return FIRST.indexOf(key);
		if (LAST.contains(key)) return 100 + LAST.indexOf(key);
		return 50;
	}

	@Override
	protected List<Button> buttons() {
		return grid;
	}

	@Override
	protected Button realms() {
		return realms;
	}

	private void layOut() {
		laidOut = children().size();
		grid.clear();
		int iconRight = width - 6;
		for (GuiEventListener child : children()) {
			// Essential draws a menu of its own, and these only stand in for its parts. They show their names when they are moved.
			if (child.getClass().getName().startsWith("gg.essential.")) continue;
			if (ThemedButtons.themed(child)) {
				grid.add((Button) child);
			} else if (child instanceof Button icon && ThemedButtons.icon(icon)) {
				iconRight -= icon.getWidth();
				icon.setX(iconRight);
				icon.setY(6);
				iconRight -= 4;
			}
		}
		grid.sort((a, b) -> Integer.compare(rank(a), rank(b)));
		realms = grid.stream().filter(button -> key(button).equals(REALMS)).findFirst().orElse(null);

		int rows = (grid.size() + 1) / 2;
		int room = height - FOOTER;
		wordScale = Math.max(1, Math.min(BIGGEST_WORD, Math.min(height / 120, width / 160)));
		int row = 23;
		while (wordScale > 1 && wordHeight() + 10 + rows * row > room - 10) {
			if (row > 20) row = 20;
			else wordScale--;
		}
		left = Math.max(12, width / 20);
		wordTop = Math.max(4, (room - wordHeight() - 10 - rows * row) / 2);
		int top = wordTop + wordHeight() + 10, column = Math.min(COLUMN, (width - left - 7) / 2);
		for (int i = 0; i < grid.size(); i++) {
			boolean alone = i == grid.size() - 1 && i % 2 == 0;
			Button button = grid.get(i);
			button.setX(left + i % 2 * (column + 3));
			button.setY(top + i / 2 * row);
			button.setSize(alone ? column * 2 + 3 : column, row - 3);
			// The Tab key goes the same way, and to the icons and the copyright line after that.
			button.setTabOrderGroup(i - grid.size());
		}
		swatchLeft = left + font.width(PneumonoClient.MINECRAFT) + 10;
	}

	private int wordHeight() {
		return WORD.length * LINE * wordScale;
	}

	@Override
	protected void drawBackground(Draw draw) {
		// Other mods can add their buttons after init.
		if (children().size() != laidOut) layOut();
		VolcanoBackground.SHARED.draw(draw, Modules.LOOK.moving.get());
	}

	@Override
	protected void drawOver(Draw draw, int mouseX, int mouseY) {
		Theme theme = Theme.current();
		draw.push(left, wordTop, wordScale);
		for (int i = 0; i < WORD.length; i++) draw.plainText(WORD[i], 0, i * LINE, i == VOLCANO ? theme.accent : theme.text);
		draw.plainText("Client", draw.textWidth(WORD[WORD.length - 1]) + 5, (WORD.length - 1) * LINE, theme.accent);
		draw.pop();

		int footer = height - 11;
		if (fits(swatchLeft - 6)) draw.plainText(PneumonoClient.MINECRAFT, left, footer, 0xFFFFFFFF);
		if (!swatchesFit()) return;
		Theme hovered = swatchAt(mouseX, mouseY);
		for (Theme t : Theme.values()) {
			int x = swatchLeft + t.ordinal() * (SWATCH + 4);
			if (t == theme || t == hovered) draw.outline(x - 2, footer - 2, SWATCH + 4, SWATCH + 4, 0xFFFFFFFF);
			draw.fill(x, footer, x + SWATCH, footer + SWATCH, t.panel);
			draw.fill(x, footer, x + SWATCH, footer + SWATCH / 2, t.accent);
		}
		if (hovered == null) return;
		// White is hard to see on the hills of the light theme.
		String name = NAMES[hovered.ordinal()];
		draw.fill(swatchLeft - 4, footer - 18, swatchLeft + draw.textWidth(name) + 4, footer - 4, 0xC0000000);
		draw.plainText(name, swatchLeft, footer - 15, 0xFFFFFFFF);
	}

	private static final String[] NAMES = names();

	private static String[] names() {
		String[] names = new String[Theme.values().length];
		for (Theme t : Theme.values()) names[t.ordinal()] = t.name().charAt(0) + t.name().substring(1).toLowerCase(Locale.ROOT) + " theme";
		return names;
	}

	/** On a narrow window the copyright line needs the space. The theme can still be picked in the client settings. */
	private boolean swatchesFit() {
		return fits(swatchLeft + Theme.values().length * (SWATCH + 4) + 6);
	}

	/** Whether the copyright line leaves this much of the bottom row free. */
	private boolean fits(int right) {
		for (GuiEventListener child : children()) {
			if (child instanceof PlainTextButton line && line.getX() < right) return false;
		}
		return true;
	}

	private Theme swatchAt(double x, double y) {
		if (!swatchesFit() || y < height - 13 || y >= height - 1 || x < swatchLeft - 2) return null;
		int i = (int) (x - swatchLeft + 2) / (SWATCH + 4);
		return i < Theme.values().length ? Theme.values()[i] : null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// "Quit Game" comes up right under the mouse after "Save and Quit to Title", so a double click there would end the game.
		if (System.nanoTime() - opened < MenuScreen.DOUBLE_CLICK) return true;
		Theme picked = event.button() == InputConstants.MOUSE_BUTTON_LEFT ? swatchAt(event.x(), event.y()) : null;
		if (picked == null) return super.mouseClicked(event, doubleClick);
		Modules.LOOK.theme.set(picked);
		PneumonoClient.save();
		return true;
	}
}
