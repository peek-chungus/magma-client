package dev.pneumono.client.hud;

import com.mojang.blaze3d.platform.Window;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.HudLayout;
import dev.pneumono.core.LastingArea;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Texts of others that start out in the same corner as our boxes: lines of the F3 screen that the player keeps on the screen, and
 * the ones of MiniHUD and FPS Display. The boxes make room for them. The client does not depend on those mods, so this asks for
 * them by name.
 */
public final class OtherTexts {
	/** How often the texts of mods are measured again. */
	private static final long REFRESH = 100_000_000L;

	private static final LastingArea LINES_LEFT = new LastingArea(), LINES_RIGHT = new LastingArea(), MINIHUD = new LastingArea(), FPS_DISPLAY = new LastingArea();
	private static long next = System.nanoTime();

	private interface Look {
		void look(long now) throws ReflectiveOperationException;
	}

	private static Look miniHud;
	private static Look fpsDisplay;

	static {
		miniHud = find("MiniHUD", MiniHud::new);
		fpsDisplay = find("FPS Display", FpsDisplay::new);
	}

	private OtherTexts() {}

	private interface Finder {
		Look find() throws ReflectiveOperationException;
	}

	private static Look find(String mod, Finder finder) {
		try {
			return finder.find();
		} catch (ClassNotFoundException e) {
			// The player does not have it.
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			PneumonoClient.LOGGER.warn("The HUD cannot keep clear of {}: {}", mod, e.toString());
		}
		return null;
	}

	/** The game draws a line of the F3 screen here, in units of its GUI. While the whole screen is open, the boxes are hidden anyway. */
	public static void debugLine(boolean onTheLeft, float left, float top, float right, float bottom) {
		if (!Game.debugScreen()) (onTheLeft ? LINES_LEFT : LINES_RIGHT).add(left, top, right, bottom, System.nanoTime());
	}

	/** Tells the layout where all of them are. The game's GUI unit is given in HUD units. */
	static void keepFree(HudLayout layout, float gameUnit) {
		long now = System.nanoTime();
		if (now - next >= 0) {
			next = now + REFRESH;
			miniHud = look("MiniHUD", miniHud, now);
			fpsDisplay = look("FPS Display", fpsDisplay, now);
		}
		keepFree(layout, HudLayout.LINES_LEFT, LINES_LEFT, gameUnit, now);
		keepFree(layout, HudLayout.LINES_RIGHT, LINES_RIGHT, gameUnit, now);
		keepFree(layout, HudLayout.MINIHUD, MINIHUD, gameUnit, now);
		keepFree(layout, HudLayout.FPS_DISPLAY, FPS_DISPLAY, gameUnit, now);
	}

	private static void keepFree(HudLayout layout, int what, LastingArea area, float gameUnit, long now) {
		if (area.shown(now)) layout.keepFree(what, gameUnit, (int) Math.floor(area.left()), (int) Math.floor(area.top()), (int) Math.ceil(area.right()), (int) Math.ceil(area.bottom()));
		else layout.keepFree(what, gameUnit, 0, 0, 0, 0);
	}

	private static Look look(String mod, Look at, long now) {
		if (at == null) return null;
		try {
			at.look(now);
			return at;
		} catch (InvocationTargetException e) {
			PneumonoClient.LOGGER.warn("The HUD cannot keep clear of {} any more: {}", mod, String.valueOf(e.getCause()));
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			PneumonoClient.LOGGER.warn("The HUD cannot keep clear of {} any more: {}", mod, e.toString());
		}
		return null;
	}

	/** Writes a list of lines into a corner that the player can pick, at half the size of normal text. */
	private static final class MiniHud implements Look {
		private static final int LINE = 11;
		private final Object main, x, y, scale, corner;
		private final Method isOn, number, fraction, picked;
		private final Object lines;

		private MiniHud() throws ReflectiveOperationException {
			Class<?> settings = Class.forName("fi.dy.masa.minihud.config.Configs$Generic");
			main = settings.getField("MAIN_RENDERING_TOGGLE").get(null);
			x = settings.getField("TEXT_POS_X").get(null);
			y = settings.getField("TEXT_POS_Y").get(null);
			scale = settings.getField("FONT_SCALE").get(null);
			corner = settings.getField("HUD_ALIGNMENT").get(null);
			isOn = main.getClass().getMethod("getBooleanValue");
			number = x.getClass().getMethod("getIntegerValue");
			fraction = scale.getClass().getMethod("getDoubleValue");
			picked = corner.getClass().getMethod("getOptionListValue");
			Class<?> writer = Class.forName("fi.dy.masa.minihud.event.RenderHandler");
			Field list = writer.getDeclaredField("lines");
			list.setAccessible(true);
			lines = list.get(writer.getMethod("getInstance").invoke(null));
		}

		@Override
		public void look(long now) throws ReflectiveOperationException {
			List<?> texts = (List<?>) lines;
			String at = ((Enum<?>) picked.invoke(corner)).name();
			boolean right = at.endsWith("RIGHT");
			// No box starts out in the middle.
			if (texts.isEmpty() || !(boolean) isOn.invoke(main) || !right && !at.endsWith("LEFT")) return;
			Minecraft mc = Minecraft.getInstance();
			Window window = mc.getWindow();
			double size = (double) fraction.invoke(scale);
			int widest = 0;
			for (Object text : texts) widest = Math.max(widest, Draw.width(mc.font, (String) text));
			float wide = (float) ((widest + 4) * size), high = (float) ((texts.size() * LINE + 2) * size);
			float sideways = (float) ((int) number.invoke(x) * size), down = (float) ((int) number.invoke(y) * size);
			float left = right ? window.getGuiScaledWidth() - sideways - wide : sideways;
			float top = at.startsWith("BOTTOM") ? window.getGuiScaledHeight() - down - high : at.startsWith("TOP") ? down : (window.getGuiScaledHeight() - high) / 2;
			MINIHUD.add(left, top, left + wide, top + high, now);
		}
	}

	/** Writes one line. Its place is in pixels of the screen. */
	private static final class FpsDisplay implements Look {
		private final Method settings;
		private final Field shown;

		private FpsDisplay() throws ReflectiveOperationException {
			settings = Class.forName("io.grayray75.mods.fpsdisplay.config.ConfigManager").getMethod("getConfig");
			shown = Class.forName("io.grayray75.mods.fpsdisplay.FpsDisplayMod").getField("ShowOverlay");
		}

		@Override
		public void look(long now) throws ReflectiveOperationException {
			Object config = settings.invoke(null);
			Class<?> kind = config.getClass();
			if (!shown.getBoolean(null) || !kind.getField("enabled").getBoolean(config) || kind.getField("textAlpha").getInt(config) <= 3) return;
			Minecraft mc = Minecraft.getInstance();
			Window window = mc.getWindow();
			String text = kind.getField("advancedStats").getBoolean(config) ? "999 FPS (999 min | 999 avg | 9999 max)" : mc.getFps() + " FPS";
			int width = Draw.width(mc.font, text);
			float size = kind.getField("textSize").getFloat(config), pixel = 1f / window.getGuiScale();
			float left = Math.min(kind.getField("offsetLeft").getInt(config) * pixel, window.getGuiScaledWidth() - width);
			float top = Math.min(kind.getField("offsetTop").getInt(config) * pixel, window.getGuiScaledHeight() - 9);
			FPS_DISPLAY.add(left, top, left + width * size, top + 9 * size, now);
		}
	}
}
