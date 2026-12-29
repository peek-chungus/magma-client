package dev.pneumono.client;

import com.mojang.blaze3d.platform.Window;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.core.HudLayout;
import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;
import dev.pneumono.core.SidebarPlace;
import net.minecraft.client.Minecraft;

import java.util.Arrays;

/** Moves and resizes what the server shows on the right, and makes the chat easier to live with. The text stays the same. */
public final class SidebarAndChat extends Module {
	private static final int LONG_HISTORY = 1000;
	/** Some servers take the sidebar away for a moment to change it. The HUD boxes wait this long before they use its place. */
	private static final long KEPT = 3_000_000_000L;
	private static final SidebarPlace AS_THE_GAME = new SidebarPlace(0, 0, 1);

	public final Setting.Bool hidden = add(new Setting.Bool("hide_sidebar", "Hide the sidebar", false));
	public final Setting.Num size = add(new Setting.Num("sidebar_size", "Sidebar size (%)", 80, 50, 150, 5));
	public final Setting.Num left = add(new Setting.Num("sidebar_left", "Move sidebar left", 0, 0, 300, 5));
	public final Setting.Num down = add(new Setting.Num("sidebar_down", "Move sidebar down", 0, -100, 100, 5));
	public final Setting.Num raise = add(new Setting.Num("raise_chat", "Raise chat (while not typing)", 0, 0, 100, 5));
	public final Setting.Bool history = add(new Setting.Bool("long_chat", "Keep 1000 chat lines, not 100", true));

	private int rows;
	/** The most rows of the last moments. */
	private int most;
	private long mostAt;
	private final int[] covered = new int[4];

	SidebarAndChat() {
		super("sidebar_and_chat", "Sidebar and chat", "Shrink, move or hide the scoreboard on the right, raise the chat, and scroll further back in it", Category.VISUAL, false);
	}

	void drawSidebar(Draw draw, Runnable original) {
		if (!on()) {
			original.run();
			return;
		}
		if (hidden.get()) return;
		SidebarPlace place = place(draw.screenWidth(), draw.screenHeight(), rows);
		draw.push(place.x(), place.y(), place.scale());
		original.run();
		draw.pop();
	}

	private SidebarPlace place(int width, int height, int rows) {
		return SidebarPlace.of(width, height, rows, size.get().floatValue() / 100, left.asInt(), down.asInt());
	}

	/** Called while the game draws the sidebar, so the place of a frame goes by the rows of the one before. */
	public void rows(int count) {
		rows = count;
		long now = System.nanoTime();
		if (count < most && now - mostAt < KEPT) return;
		most = count;
		mostAt = now;
	}

	/** Left, top, right and bottom of the sidebar in units of the game's GUI, or all zero if there is none. */
	public int[] covered() {
		Arrays.fill(covered, 0);
		if (most > 0 && System.nanoTime() - mostAt < KEPT) {
			Window window = Minecraft.getInstance().getWindow();
			int width = window.getGuiScaledWidth(), height = window.getGuiScaledHeight();
			(on() ? place(width, height, most) : AS_THE_GAME).covers(covered, width, height, most);
		}
		return covered;
	}

	/** Tells the layout of the HUD where the sidebar is now. The game's GUI unit is given in HUD units. */
	public void keepFree(HudLayout layout, float gameUnit) {
		int[] c = covered();
		layout.keepFree(HudLayout.SIDEBAR, gameUnit, c[0], c[1], c[2], c[3]);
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
