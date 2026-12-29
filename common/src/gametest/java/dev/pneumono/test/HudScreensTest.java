package dev.pneumono.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.Modules;
import dev.pneumono.client.gui.HudEditorScreen;
import dev.pneumono.client.gui.HudPresetScreen;
import dev.pneumono.client.hud.HudItem;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.HudPreset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.EditBox;

/** The HUD screens right after the game starts. Must run first: opening a world hides the crash this looks for. */
public final class HudScreensTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		HudPreset before = HudPreset.of(Modules.HUD);
		context.runOnClient(mc -> HudPreset.defaults(Modules.HUD, "fps", "armor", "keystrokes").apply(Modules.HUD));
		context.setScreen(() -> new HudPresetScreen(null));
		context.waitTicks(3);
		context.takeScreenshot("hud-presets-before-any-world");
		context.setScreen(() -> new HudEditorScreen(null));
		context.waitTicks(3);
		context.takeScreenshot("hud-editor-before-any-world");

		// A box on top of the Done button must not stop it from working.
		HudItem fps = Modules.HUD.getFirst();
		context.runOnClient(mc -> {
			int w = Game.screen().width;
			int h = Game.screen().height;
			fps.position.moveTo(w / 2 + 20, h / 2 + 16, w, h, fps.width(), fps.height(), 0);
		});
		context.waitTicks(3);
		context.takeScreenshot("hud-editor-box-on-button");
		double[] at = context.computeOnClient(mc -> {
			double unit = mc.getWindow().getGuiScale() * Game.uiScale();
			return new double[] {(Game.screen().width / 2.0 + 30) * unit, (Game.screen().height / 2.0 + 24) * unit};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		if (context.computeOnClient(mc -> Game.screen() instanceof HudEditorScreen)) throw new AssertionError("the box blocked the Done button");

		// Undo must still know the player's own layout after leaving the screen, and a pasted code must still be there.
		HudPreset mine = HudPreset.of(Modules.HUD);
		HudPreset friend = HudPreset.defaults(Modules.HUD, "clock", "cps");
		context.runOnClient(mc -> mc.keyboardHandler.setClipboard(friend.code()));
		context.setScreen(() -> new HudPresetScreen(null));
		context.clickScreenButton("Paste code");
		context.waitTicks(3);
		context.takeScreenshot("hud-presets-pasted");
		context.clickScreenButton("Use this");
		if (!HudPreset.of(Modules.HUD).equals(friend)) throw new AssertionError("the pasted HUD was not used");
		context.setScreen(() -> null);
		context.setScreen(() -> new HudPresetScreen(null));
		context.waitTicks(3);
		context.takeScreenshot("hud-presets-after-reopening");
		typingSurvivesResize(context);
		context.clickScreenButton("Undo");
		if (!HudPreset.of(Modules.HUD).equals(mine)) throw new AssertionError("undo did not bring back the player's own HUD");
		context.setScreen(() -> null);
		context.runOnClient(mc -> before.apply(Modules.HUD));
	}

	private static void typingSurvivesResize(ClientGameTestContext context) {
		context.runOnClient(mc -> Game.screen().setFocused(name()));
		context.getInput().typeChars("my !");
		context.runOnClient(mc -> name().moveCursorTo(3, false));
		context.getInput().resizeWindow(1000, 700);
		context.waitTick();
		context.getInput().typeChars("hud");
		context.waitTick();
		String typed = context.computeOnClient(mc -> name().getValue());
		context.getInput().resizeWindow(854, 480);
		context.waitTick();
		if (!typed.equals("my hud!")) throw new AssertionError("typing \"hud\" into \"my !\" after a new window size gave \"" + typed + "\"");
	}

	private static EditBox name() {
		return Game.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
	}
}
