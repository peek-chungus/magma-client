package dev.pneumono.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.Modules;
import dev.pneumono.client.gui.HudEditorScreen;
import dev.pneumono.client.gui.HudPresetScreen;
import dev.pneumono.client.gui.MenuScreen;
import dev.pneumono.client.hud.HudItem;
import dev.pneumono.client.hud.HudRenderer;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.HudPreset;
import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;
import dev.pneumono.core.UiScale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import java.util.List;

/** What a new player sees: every setting at its default, on a 1440p monitor and in the launcher's small window. */
public final class DefaultsTest implements FabricClientGameTest {
	private static final int[][] SIZES = {{2560, 1440}, {1920, 1080}, {854, 480}};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		List<Boolean> before = Modules.ALL.stream().map(Module::on).toList();
		for (Module m : Modules.ALL) {
			m.enabled.reset();
			for (Setting<?> s : m.settings()) if (!(m instanceof HudItem)) s.reset();
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Chunks.waitFor(world);
			for (String command : List.of("scoreboard objectives add kills dummy \"Skyblock\"", "scoreboard objectives setdisplay sidebar kills",
					"scoreboard players set Coins kills 10", "scoreboard players set Level kills 9", "scoreboard players set Players kills 8",
					"scoreboard players set Kills kills 7", "scoreboard players set Deaths kills 6", "scoreboard players set Time kills 5",
					"effect give @a speed 120 1", "effect give @a strength 90", "item replace entity @a armor.head with diamond_helmet",
					"item replace entity @a armor.chest with diamond_chestplate", "item replace entity @a armor.legs with diamond_leggings",
					"item replace entity @a armor.feet with diamond_boots", "item replace entity @a weapon.mainhand with diamond_sword",
					"say hello", "say this is what chat looks like", "say gg")) world.getServer().runCommand(command);
			// Long enough for the advancement pop-up to leave.
			context.waitTicks(140);
			for (int[] size : SIZES) {
				String at = "-" + size[0] + "x" + size[1];
				context.getInput().resizeWindow(size[0], size[1]);
				context.waitTicks(10);
				context.takeScreenshot("defaults-1-hud" + at);
				List<Boolean> on = Modules.HUD.stream().map(Module::on).toList();
				Modules.HUD.forEach(m -> m.enabled.set(true));
				context.waitTicks(10);
				context.takeScreenshot("defaults-2-every-box" + at);
				check(shownApart(context), "HUD boxes overlap on screen at" + at);
				context.setScreen(() -> new HudEditorScreen(null));
				context.takeScreenshot("defaults-3-editor" + at);
				dragFps(context, size);
				for (int i = 0; i < on.size(); i++) Modules.HUD.get(i).enabled.set(on.get(i));
				// The launcher's small window has no room for every box at once without covering the server's sidebar.
				check(size[0] < 1000 || boxesApart(context, HudPreset.defaults(Modules.HUD, Modules.HUD.stream().map(m -> m.id).toArray(String[]::new))), "HUD boxes overlap at" + at);
				HudPresetScreen.builtIn().forEach((name, preset) -> check(boxesApart(context, preset), name + " boxes overlap at" + at));
				context.setScreen(() -> new MenuScreen(null));
				context.takeScreenshot("defaults-4-menu" + at);
				context.setScreen(() -> new HudPresetScreen(null));
				context.takeScreenshot("defaults-5-presets" + at);
				context.setScreen(() -> null);
			}
		}
		context.getInput().resizeWindow(854, 480);
		for (int i = 0; i < before.size(); i++) Modules.ALL.get(i).enabled.set(before.get(i));
	}

	/** Whether no box covers another one where the game really draws them. */
	static boolean shownApart(ClientGameTestContext context) {
		return context.computeOnClient(mc -> {
			int width = UiScale.units(mc.getWindow().getGuiScaledWidth(), Game.uiScale());
			int height = UiScale.units(mc.getWindow().getGuiScaledHeight(), Game.uiScale());
			List<int[]> boxes = Modules.HUD.stream().filter(m -> m.on() && m.width() > 0).map(m -> {
				int x = HudRenderer.x(width, height, m);
				int y = HudRenderer.y(width, height, m);
				return new int[] {x, y, x + HudRenderer.scaledWidth(m), y + HudRenderer.scaledHeight(m)};
			}).toList();
			return boxes.stream().allMatch(a -> boxes.stream().allMatch(b -> a == b || a[0] >= b[2] || b[0] >= a[2] || a[1] >= b[3] || b[1] >= a[3]));
		});
	}

	/** Drags the FPS box with a real mouse to the middle of the window. It must land where the mouse let go. */
	private static void dragFps(ClientGameTestContext context, int[] size) {
		HudItem fps = Modules.HUD.getFirst();
		double unit = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale() * Game.uiScale());
		context.getInput().setCursorPos(10 * unit, 10 * unit);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
		context.getInput().setCursorPos(size[0] / 2.0, size[1] / 4.0);
		context.waitTick();
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
		context.takeScreenshot("defaults-3-dragged-" + size[0] + "x" + size[1]);
		double x = context.computeOnClient(mc -> (double) HudRenderer.x(Game.screen().width, Game.screen().height, fps)) * unit;
		double y = context.computeOnClient(mc -> (double) HudRenderer.y(Game.screen().width, Game.screen().height, fps)) * unit;
		check(Math.abs(x - (size[0] / 2.0 - 6 * unit)) <= 5 * unit && Math.abs(y - (size[1] / 4.0 - 6 * unit)) <= 5 * unit, "the box landed at " + x + ", " + y);
		fps.position.reset();
	}

	private static boolean boxesApart(ClientGameTestContext context, HudPreset preset) {
		return context.computeOnClient(mc -> {
			float scale = Game.uiScale();
			int w = UiScale.units(mc.getWindow().getGuiScaledWidth(), scale);
			int h = UiScale.units(mc.getWindow().getGuiScaledHeight(), scale);
			List<HudItem> shown = Modules.HUD.stream().filter(m -> preset.box(m.id).on()).toList();
			for (HudItem a : shown) {
				a.prepare(true);
				for (HudItem b : shown) {
					if (a == b) break;
					int ax = preset.box(a.id).position().x(w, a.width());
					int ay = preset.box(a.id).position().y(h, a.height());
					int bx = preset.box(b.id).position().x(w, b.width());
					int by = preset.box(b.id).position().y(h, b.height());
					if (ax < bx + b.width() && bx < ax + a.width() && ay < by + b.height() && by < ay + a.height()) return false;
				}
			}
			return true;
		});
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
