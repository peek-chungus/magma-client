package dev.pneumono.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.Game;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;

/** Zoom is on C, where the game also has "Save Hotbar Activator". Zooming must not touch a creative player's saved hotbars. */
public final class ZoomKeyTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		boolean on = Modules.ZOOM.on();
		Modules.ZOOM.enabled.set(true);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Chunks.waitFor(world);
			world.getServer().runCommand("gamemode creative @a");
			world.getServer().runCommand("item replace entity @a hotbar.0 with stone");
			context.waitTicks(10);
			check(context.computeOnClient(mc -> PneumonoClient.ZOOM_KEY.same(mc.options.keySaveHotbarActivator)), "zoom and save hotbar are not on the same key, so this tests nothing");

			slotWhileHolding(context, 2);
			check(saved(context, 2) == 0, "zooming and pressing 3 saved over hotbar 3");
			check(slot(context) == 2, "zooming and pressing 3 went to slot " + (slot(context) + 1));
			check(status(context).equals("Hotbar not saved: C also zooms. You can change that in Controls"), "zooming and pressing 3 in creative said \"" + status(context) + "\"");
			context.takeScreenshot("zoom-hotbar-not-saved");

			Modules.ZOOM.enabled.set(false);
			slotWhileHolding(context, 3);
			check(saved(context, 3) == 1, "with zoom off, C and 4 must still save the hotbar");
			Modules.ZOOM.enabled.set(true);

			bindZoom(context, "x");
			slotWhileHolding(context, 1);
			check(slot(context) == 1, "zooming with X and pressing 2 went to slot " + (slot(context) + 1));
			check(context.computeOnClient(mc -> !mc.player.getInventory().getItem(0).isEmpty()), "zooming with X and pressing 2 loaded a saved hotbar over the player's items");
			check(status(context).startsWith("Hotbar not loaded: X"), "zooming with X and pressing 2 in creative said \"" + status(context) + "\"");

			context.runOnClient(mc -> Game.showStatus(""));
			world.getServer().runCommand("gamemode survival @a");
			context.waitTicks(5);
			slotWhileHolding(context, 4);
			check(status(context).isEmpty(), "zooming and pressing 5 in survival said \"" + status(context) + "\"");
		} finally {
			bindZoom(context, "c");
			Modules.ZOOM.enabled.set(on);
		}
	}

	private static void slotWhileHolding(ClientGameTestContext context, int slot) {
		context.getInput().holdKey(PneumonoClient.ZOOM_KEY);
		context.waitTicks(3);
		context.getInput().pressKey(o -> o.keyHotbarSlots[slot]);
		context.waitTicks(3);
		context.getInput().releaseKey(PneumonoClient.ZOOM_KEY);
		context.waitTicks(3);
	}

	private static void bindZoom(ClientGameTestContext context, String key) {
		context.runOnClient(mc -> {
			PneumonoClient.ZOOM_KEY.setKey(InputConstants.getKey("key.keyboard." + key));
			KeyMapping.resetMapping();
		});
	}

	private static int saved(ClientGameTestContext context, int hotbar) {
		return context.computeOnClient(mc -> mc.getHotbarManager().get(hotbar).isEmpty() ? 0 : 1);
	}

	/** The line above the hotbar. */
	private static String status(ClientGameTestContext context) {
		return context.computeOnClient(Overlay::status);
	}

	private static int slot(ClientGameTestContext context) {
		return context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
