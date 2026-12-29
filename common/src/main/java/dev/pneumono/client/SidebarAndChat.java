package dev.pneumono.client;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;

/** Moves and resizes what the server shows on the right, and makes the chat easier to live with. The text stays the same. */
public final class SidebarAndChat extends Module {
	private static final int LONG_HISTORY = 1000;

	public final Setting.Bool hidden = add(new Setting.Bool("hide_sidebar", "Hide the sidebar", false));
	public final Setting.Num size = add(new Setting.Num("sidebar_size", "Sidebar size (%)", 80, 50, 150, 5));
	public final Setting.Num left = add(new Setting.Num("sidebar_left", "Move sidebar left", 0, 0, 300, 5));
	public final Setting.Num down = add(new Setting.Num("sidebar_down", "Move sidebar down", 0, -100, 100, 5));
	public final Setting.Num raise = add(new Setting.Num("raise_chat", "Raise chat (while not typing)", 0, 0, 100, 5));
	public final Setting.Bool history = add(new Setting.Bool("long_chat", "Keep 1000 chat lines, not 100", true));

	SidebarAndChat() {
		super("sidebar_and_chat", "Sidebar and chat", "Shrink, move or hide the scoreboard on the right, raise the chat, and scroll further back in it", Category.VISUAL, false);
	}

	void drawSidebar(Draw draw, Runnable original) {
		if (!on()) {
			original.run();
			return;
		}
		if (hidden.get()) return;
		float scale = size.get().floatValue() / 100;
		// The middle of the right edge stays where it is.
		draw.push(Math.round(draw.screenWidth() * (1 - scale)) - left.asInt(), Math.round(draw.screenHeight() / 2F * (1 - scale)) + down.asInt(), scale);
		original.run();
		draw.pop();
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

	public int chatLines(int normal) {
		return on() && history.get() ? LONG_HISTORY : normal;
	}
}
