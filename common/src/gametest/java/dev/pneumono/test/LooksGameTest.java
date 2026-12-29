package dev.pneumono.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.Modules;
import dev.pneumono.client.gui.ClientTitleScreen;
import dev.pneumono.client.gui.HudEditorScreen;
import dev.pneumono.client.gui.HudPresetScreen;
import dev.pneumono.client.gui.MenuScreen;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.HudPreset;
import dev.pneumono.core.Theme;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

import java.util.List;

/** Title screen, themes and HUD presets. */
public final class LooksGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		boolean on = Modules.LOOK.on();
		Modules.LOOK.enabled.set(true);
		context.setScreen(TitleScreen::new);
		context.waitForScreen(ClientTitleScreen.class);
		check(context, "a text button is outside the grid", context.computeOnClient(mc -> Game.screen().children().stream()
				.allMatch(c -> !(c instanceof Button b) || b instanceof PlainTextButton || b.getWidth() <= 24 || b.getY() > 100)));
		context.getInput().setCursorPos(200, 295);
		context.waitTicks(2);
		context.takeScreenshot("looks-title-hover");
		context.getInput().setCursorPos(0, 0);
		for (Theme theme : Theme.values()) {
			Modules.LOOK.theme.set(theme);
			context.waitTicks(2);
			context.takeScreenshot("looks-title-" + theme.name().toLowerCase());
			context.setScreen(() -> new MenuScreen(null));
			context.takeScreenshot("looks-menu-" + theme.name().toLowerCase());
			context.setScreen(() -> null);
			context.waitForScreen(ClientTitleScreen.class);
		}
		Modules.LOOK.theme.reset();
		sizes(context);
		narrow(context);

		int scale = context.computeOnClient(mc -> mc.options.guiScale().get());
		context.runOnClient(mc -> mc.options.guiScale().set(1));
		context.getInput().resizeWindow(2560, 1440);
		context.waitTicks(3);
		context.takeScreenshot("looks-title-scale-1");
		context.runOnClient(mc -> mc.options.guiScale().set(scale));
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(3);

		press(context, "menu.singleplayer");
		context.waitTicks(5);
		check(context, "singleplayer opened " + name(context), context.computeOnClient(mc -> !(Game.screen() instanceof TitleScreen)));
		context.setScreen(() -> null);
		press(context, "menu.options");
		context.waitForScreen(OptionsScreen.class);
		context.setScreen(() -> null);
		press(context, "Client settings");
		context.waitForScreen(MenuScreen.class);

		Modules.LOOK.enabled.set(false);
		context.setScreen(() -> null);
		check(context, "off should show the normal title screen", context.computeOnClient(mc -> Game.screen().getClass() == TitleScreen.class));
		context.waitTicks(20);
		context.takeScreenshot("looks-title-normal");
		press(context, "Client settings");
		context.waitForScreen(MenuScreen.class);
		context.setScreen(() -> null);
		Modules.LOOK.enabled.set(true);
		context.setScreen(() -> null);

		HudPreset before = HudPreset.of(Modules.HUD);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Chunks.waitFor(world);
			context.setScreen(() -> new HudPresetScreen(null));
			context.takeScreenshot("looks-presets-now");
			String shared = HudPreset.defaults(Modules.HUD, "clock").code();
			context.runOnClient(mc -> mc.keyboardHandler.setClipboard(shared));
			press(context, "Paste code");
			check(context, "pasting must not change the HUD", HudPreset.of(Modules.HUD).equals(before));
			context.takeScreenshot("looks-presets-pasted");
			press(context, "Use this");
			check(context, "the pasted HUD was not used", HudPreset.of(Modules.HUD).code().equals(shared));
			press(context, "Undo");
			check(context, "undo did not bring the HUD back", HudPreset.of(Modules.HUD).equals(before));
			for (int i = 1; i <= 4; i++) {
				int row = i;
				context.runOnClient(mc -> Game.screen().mouseClicked(new MouseButtonEvent((Math.max(8, Game.screen().width / 2 - 200) + 20) * Game.uiScale(), (32 + 15 * row + 5) * Game.uiScale(),
						new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false));
				context.takeScreenshot("looks-presets-" + i);
			}
			context.setScreen(() -> new MenuScreen(null));
			context.takeScreenshot("looks-menu-world");
			context.setScreen(() -> new HudEditorScreen(null));
			context.takeScreenshot("looks-editor-world");
			context.setScreen(() -> null);
			pauseMenu(context);
		}
		context.waitForScreen(ClientTitleScreen.class);
		Modules.LOOK.enabled.set(on);
	}

	/** The pause menu leads to the settings and back, and keeps its buttons apart and on the screen. */
	private static void pauseMenu(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitForScreen(PauseScreen.class);
		for (int[] size : new int[][] {{2560, 1440}, {640, 480}, {854, 480}}) {
			context.getInput().resizeWindow(size[0], size[1]);
			context.waitTicks(3);
			context.takeScreenshot("looks-pause-" + size[0] + "x" + size[1]);
			for (int visit = 0; visit < 2; visit++) {
				String problem = context.computeOnClient(mc -> pauseProblem(Game.screen()));
				check(context, "pause menu at " + size[0] + "x" + size[1] + ": " + problem, problem == null);
				press(context, "Client settings");
				context.waitForScreen(MenuScreen.class);
				context.getInput().pressKey(InputConstants.KEY_ESCAPE);
				context.waitForScreen(PauseScreen.class);
			}
		}
		context.setScreen(() -> new PauseScreen(false));
		check(context, "F3 and Esc should pause without any button", context.computeOnClient(mc -> buttons(Game.screen()).isEmpty()));
		context.setScreen(() -> null);
	}

	private static String pauseProblem(Screen screen) {
		List<Button> buttons = buttons(screen);
		if (buttons.stream().filter(b -> b.getMessage().getString().equals("Client settings")).count() != 1) return "not one settings button";
		for (Button a : buttons) {
			if (a.getX() < 0 || a.getY() < 0 || a.getRight() > screen.width || a.getBottom() > screen.height) return a.getMessage().getString() + " is off the screen";
			for (Button b : buttons) {
				if (a != b && a.getX() < b.getRight() && b.getX() < a.getRight() && a.getY() < b.getBottom() && b.getY() < a.getBottom()) {
					return a.getMessage().getString() + " covers " + b.getMessage().getString();
				}
			}
		}
		return null;
	}

	private static List<Button> buttons(Screen screen) {
		return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
	}

	private static void sizes(ClientGameTestContext context) {
		int[][] sizes = {{640, 480}, {1280, 720}, {1920, 1080}, {854, 480}, {2560, 1440}};
		for (int[] size : sizes) {
			context.getInput().resizeWindow(size[0], size[1]);
			context.waitTicks(3);
			context.takeScreenshot("looks-title-" + size[0] + "x" + size[1]);
			context.setScreen(() -> new HudPresetScreen(null));
			context.takeScreenshot("looks-presets-" + size[0] + "x" + size[1]);
			context.setScreen(() -> null);
		}
	}

	/** With the Unicode font, everything is drawn at twice the size or more, also in a small window. */
	private static void narrow(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.forceUnicodeFont().set(true));
		context.getInput().resizeWindow(400, 900);
		context.waitTicks(10);
		context.takeScreenshot("looks-title-narrow");
		String covered = context.computeOnClient(mc -> {
			for (var child : Game.screen().children()) {
				if (!(child instanceof PlainTextButton line)) continue;
				for (Drawn.Text text : Drawn.onScreen()) {
					if (text.overlaps(line.getX(), line.getY(), line.getX() + line.getWidth(), line.getY() + line.getHeight())) return text.text();
				}
			}
			return null;
		});
		int width = context.computeOnClient(mc -> Game.screen().width);
		boolean inside = context.computeOnClient(mc -> Game.screen().children().stream().allMatch(c -> !(c instanceof Button b) || b.getX() >= 0 && b.getX() + b.getWidth() <= Game.screen().width));
		context.runOnClient(mc -> mc.options.forceUnicodeFont().set(false));
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(10);
		check(context, "the window was not narrow, but " + width, width == 200);
		check(context, "\"" + covered + "\" is drawn over the copyright line", covered == null);
		check(context, "a button runs off the side of a narrow window", inside);
	}

	/** Presses a button by its translation key or its text, through the button itself. */
	private static void press(ClientGameTestContext context, String label) {
		context.clickScreenButton(label);
	}

	private static String name(ClientGameTestContext context) {
		return context.computeOnClient(mc -> String.valueOf(Game.screen()));
	}

	private static void check(ClientGameTestContext context, String problem, boolean ok) {
		if (!ok) throw new AssertionError(problem);
	}
}
