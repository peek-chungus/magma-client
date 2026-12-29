package dev.pneumono.client;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;
import dev.pneumono.core.SidebarPlace;

/** Moves and resizes what the server shows on the right, and makes the chat easier to live with. The text stays the same. */
public final class SidebarAndChat extends Module {
	private static final int LONG_HISTORY = 1000;

	public final Setting.Bool hidden = add(new Setting.Bool("hide_sidebar", "Hide the sidebar", false));
	public final Setting.Num size = add(new Setting.Num("sidebar_size", "Sidebar size (%)", 80, 50, 150, 5));
	public final Setting.Num left = add(new Setting.Num("sidebar_left", "Move sidebar left", 0, 0, 300, 5));
	public final Setting.Num down = add(new Setting.Num("sidebar_down", "Move sidebar down", 0, -100, 100, 5));
	public final Setting.Num raise = add(new Setting.Num("raise_chat", "Raise chat (while not typing)", 0, 0, 100, 5));
	public final Setting.Bool history = add(new Setting.Bool("long_chat", "Keep 1000 chat lines, not 100", true));

	private int rows;

	SidebarAndChat() {
		super("sidebar_and_chat", "Sidebar and chat", "Shrink, move or hide the scoreboard on the right, raise the chat, and scroll further back in it", Category.VISUAL, false);
	}

	void drawSidebar(Draw draw, Runnable original) {
		if (!on()) {
			original.run();
			return;
		}
		if (hidden.get()) return;
		SidebarPlace place = SidebarPlace.of(draw.screenWidth(), draw.screenHeight(), rows, size.get().floatValue() / 100, left.asInt(), down.asInt());
		draw.push(place.x(), place.y(), place.scale());
		original.run();
		draw.pop();
	}

	/** Called while the game draws the sidebar, so the place of a frame goes by the rows of the one before. */
	public void rows(int count) {
		rows = count;
	}

	void drawChat(Draw draw, Runnable original) {
		if (!on() || raise.asInt() == 0) {
			original.run();
			return;
		}
		draw.push(0, -raise.asInt(), 1);
		original.run();
		draw.pop();
	}

	/** Another mod may already keep more. */
	public int chatLines(int normal) {
		return on() && history.get() ? Math.max(normal, LONG_HISTORY) : normal;
	}
}
