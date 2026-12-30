package dev.pneumono.client.platform;

import dev.pneumono.client.gui.ThemedButtons;
import dev.pneumono.core.UiScale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Base for the client's screens, drawn at the client's own size. Subclasses draw under and over the buttons. */
public abstract class ClientScreen extends Screen {
	/** The size of the widgets that are being drawn right now, next to the game's own GUI. */
	private static float widgetScale = 1;
	private final Screen parent;
	private float scale = 1;

	protected ClientScreen(Component title, Screen parent) {
		super(title);
		this.parent = parent;
	}

	/** Adds the buttons. {@link #width} and {@link #height} are in the client's own units by now. */
	protected abstract void build();

	@Override
	protected final void init() {
		int gameWidth = minecraft.getWindow().getGuiScaledWidth(), gameHeight = minecraft.getWindow().getGuiScaledHeight();
		scale = UiScale.fitting(Game.uiScale(), gameWidth, gameHeight, neededWidth(), neededHeight());
		width = UiScale.units(gameWidth, scale);
		height = UiScale.units(gameHeight, scale);
		build();
	}

	/** Less room than this makes the screen smaller. Most screens find a place for everything themselves. */
	protected int neededWidth() {
		return 1;
	}

	protected int neededHeight() {
		return 1;
	}

	/** What to multiply the units of this screen by to get the game's. */
	public final float scale() {
		return scale;
	}

	/** True when the HUD would get in the way of this screen. */
	public boolean hidesHud() {
		return false;
	}

	protected void drawUnder(Draw draw, int mouseX, int mouseY) {}

	protected void drawOver(Draw draw, int mouseX, int mouseY) {}

	/** Return true to replace the normal blurred background. This one is drawn at the game's size. */
	protected boolean drawBackground(Draw draw) {
		return false;
	}

	@Override
	public final void extractBackground(GuiGraphicsExtractor graphics) {
		if (!drawBackground(new Draw(graphics))) super.extractBackground(graphics);
	}

	@Override
	public final void extractRenderState(GuiGraphicsExtractor graphics) {
		int mouseX = (int) (graphics.mouseX() / scale);
		int mouseY = (int) (graphics.mouseY() / scale);
		Draw draw = new Draw(graphics).scaled(scale);
		drawUnder(draw, mouseX, mouseY);
		widgetScale = scale;
		try {
			super.extractRenderState(graphics);
		} finally {
			widgetScale = 1;
		}
		ThemedButtons.paint(draw, children(), mouseX, mouseY);
		drawOver(draw, mouseX, mouseY);
		draw.pop();
	}

	/** Where the mouse is for the widgets that are being drawn. The game reads its narrator texts and the shape of the pointer from it. */
	public static int widgetMouse(int position) {
		return widgetScale == 1 ? position : (int) (position / widgetScale);
	}

	private MouseButtonEvent scaled(MouseButtonEvent event) {
		return new MouseButtonEvent(event.x() / scale, event.y() / scale, event.buttonInfo());
	}

	@Override
	public final boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return clicked(scaled(event), doubleClick);
	}

	@Override
	public final boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		return dragged(scaled(event), dx / scale, dy / scale);
	}

	@Override
	public final boolean mouseReleased(MouseButtonEvent event) {
		return released(scaled(event));
	}

	@Override
	public final boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		return scrolled(x / scale, y / scale, scrollX, scrollY);
	}

	/** Mouse events in the client's own units. */
	protected boolean clicked(MouseButtonEvent event, boolean doubleClick) {
		return super.mouseClicked(event, doubleClick);
	}

	protected boolean dragged(MouseButtonEvent event, double dx, double dy) {
		return super.mouseDragged(event, dx, dy);
	}

	protected boolean released(MouseButtonEvent event) {
		return super.mouseReleased(event);
	}

	protected boolean scrolled(double x, double y, double scrollX, double scrollY) {
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public void onClose() {
		Game.setScreen(parent);
	}

	/** Opened from the Esc menu, it keeps the world paused as it was there. */
	@Override
	public boolean isPauseScreen() {
		return parent != null && parent.isPauseScreen();
	}

	/** Like the game's own settings. Otherwise the menu would shut itself at once while the player stands in a nether portal. */
	@Override
	public boolean isAllowedInPortal() {
		return true;
	}
}
