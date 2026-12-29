package dev.pneumono.test;

import dev.pneumono.client.Crosshair;
import dev.pneumono.client.Modules;
import dev.pneumono.client.gui.HudEditorScreen;
import dev.pneumono.client.gui.MenuScreen;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.function.Function;

/** The sprint toggle, crosshair, server lock, food info, item counter, sidebar and chat. */
public final class NewFeaturesTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		List<Boolean> before = Modules.ALL.stream().map(m -> m.enabled.get()).toList();
		reset();
		context.getInput().resizeWindow(1920, 1080);
		// Boxes with items must also open where no world has been loaded yet.
		Modules.HUD.forEach(m -> m.enabled.set(true));
		Modules.ARMOR.enabled.set(false);
		context.setScreen(() -> new HudEditorScreen(null));
		context.waitTicks(3);
		context.takeScreenshot("features-0-editor-without-world");
		context.setScreen(() -> null);
		reset();
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Chunks.waitFor(world);
			crosshair(context);
			items(context, world);
			smallWindow(context);
			sidebarAndChat(context, world);
		}
		reset();
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(); var connection = server.connect()) {
			Chunks.waitFor(connection);
			toggle(context, server, "sprint", o -> o.keySprint, () -> context.getInput().holdKey(o -> o.keyUp));
			context.getInput().releaseKey(o -> o.keyUp);
			Modules.SPRINT_TOGGLE.sneak.set(true);
			toggle(context, server, "sneak", o -> o.keyShift, () -> {});
			lock(context);
		} finally {
			reset();
			for (int i = 0; i < before.size(); i++) Modules.ALL.get(i).enabled.set(before.get(i));
			context.getInput().resizeWindow(854, 480);
		}
	}

	private static void reset() {
		for (Module m : Modules.ALL) {
			m.enabled.reset();
			m.settings().forEach(Setting::reset);
		}
	}

	private static void crosshair(ClientGameTestContext context) {
		context.takeScreenshot("features-1-crosshair-off");
		Modules.CROSSHAIR.enabled.set(true);
		for (Crosshair.Shape shape : Crosshair.Shape.values()) {
			Modules.CROSSHAIR.shape.set(shape);
			context.waitTick();
			context.takeScreenshot("features-1-crosshair-" + shape.name().toLowerCase());
		}
		Modules.CROSSHAIR.shape.reset();
		context.setScreen(() -> new MenuScreen(null));
		context.clickScreenButton("Game");
		context.takeScreenshot("features-1-menu-game");
		context.clickScreenButton("Crosshair settings");
		context.waitTick();
		context.takeScreenshot("features-1-menu-crosshair");
		context.setScreen(() -> null);
	}

	private static void items(ClientGameTestContext context, TestSingleplayerContext world) {
		Modules.FOOD.enabled.set(true);
		Modules.ITEMS.enabled.set(true);
		for (String command : List.of("give @a arrow 100", "give @a spectral_arrow 5", "give @a totem_of_undying", "give @a ender_pearl 16",
				"give @a golden_apple 3", "item replace entity @a weapon.mainhand with cooked_beef 5", "item replace entity @a weapon.offhand with shield")) world.getServer().runCommand(command);
		context.waitTicks(20);
		context.takeScreenshot("features-2-food-and-items");
		List<String> lines = context.computeOnClient(mc -> new ItemStack(Items.COOKED_BEEF)
				.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL).stream().map(l -> l.getString()).toList());
		check(lines.contains("+8 food, +12.8 saturation"), "steak says " + lines);
		check(context.computeOnClient(mc -> new ItemStack(Items.STICK)
				.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL).size()) == 1, "a stick has a food line");
	}

	/** The window the launcher opens has the least room for the boxes. */
	private static void smallWindow(ClientGameTestContext context) {
		List<Boolean> before = Modules.HUD.stream().map(m -> m.enabled.get()).toList();
		Modules.HUD.forEach(m -> m.enabled.set(true));
		Modules.SPRINT_TOGGLE.enabled.set(true);
		context.getInput().resizeWindow(854, 480);
		context.getInput().pressKey(o -> o.keySprint);
		for (boolean items : new boolean[] {true, false}) {
			Modules.ITEMS.enabled.set(items);
			context.waitTicks(10);
			context.takeScreenshot("features-2-small-window" + (items ? "" : "-no-items"));
			check(Modules.SPRINT_STATUS.width() > 0, "the sprint status is missing");
			check(DefaultsTest.shownApart(context), "HUD boxes overlap in a small window, with the item counter " + items);
		}
		context.getInput().pressKey(o -> o.keySprint);
		context.waitTick();
		Modules.SPRINT_TOGGLE.enabled.set(false);
		for (int i = 0; i < before.size(); i++) Modules.HUD.get(i).enabled.set(before.get(i));
		context.getInput().resizeWindow(1920, 1080);
		context.waitTicks(3);
	}

	private static void sidebarAndChat(ClientGameTestContext context, TestSingleplayerContext world) {
		for (String command : List.of("scoreboard objectives add kills dummy \"Skyblock\"", "scoreboard objectives setdisplay sidebar kills",
				"scoreboard players set Coins kills 10", "scoreboard players set Level kills 9", "scoreboard players set Players kills 8")) world.getServer().runCommand(command);
		context.waitTicks(10);
		Modules.HUD.getFirst().enabled.set(false);
		Modules.SIDEBAR_AND_CHAT.enabled.set(true);
		Modules.SIDEBAR_AND_CHAT.left.set(50.0);
		// Long enough for the name of the held item to fade away.
		context.waitTicks(60);
		CrowdTest.compare(context, "sidebar-moved");
		Modules.CROWDS.enabled.reset();
		Modules.SIDEBAR_AND_CHAT.left.reset();
		Modules.SIDEBAR_AND_CHAT.enabled.set(false);
		check(chatLines(context, 150) == 100, "the game should keep 100 lines");
		context.takeScreenshot("features-3-sidebar-off");
		Modules.SIDEBAR_AND_CHAT.enabled.set(true);
		Modules.SIDEBAR_AND_CHAT.raise.set(30.0);
		check(chatLines(context, 150) == 250, "long chat did not keep the lines");
		context.takeScreenshot("features-3-sidebar-small-chat-raised");
		Modules.SIDEBAR_AND_CHAT.size.set(150.0);
		Modules.SIDEBAR_AND_CHAT.left.set(50.0);
		context.waitTick();
		context.takeScreenshot("features-3-sidebar-big-moved");
		Modules.SIDEBAR_AND_CHAT.hidden.set(true);
		context.waitTick();
		context.takeScreenshot("features-3-sidebar-hidden");
		Modules.SIDEBAR_AND_CHAT.enabled.set(false);
		check(chatLines(context, 1) == 100, "turned off, chat should be back to 100 lines");
	}

	/** Adds lines, and returns how many the chat holds after that. */
	private static int chatLines(ClientGameTestContext context, int add) {
		context.runOnClient(mc -> {
			for (int i = 1; i <= add; i++) Game.showMessage("line " + i);
		});
		context.waitTick();
		return context.computeOnClient(mc -> {
			try {
				var field = ChatComponent.class.getDeclaredField("allMessages");
				field.setAccessible(true);
				return ((List<?>) field.get(Game.chat())).size();
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}

	/** One press starts it, it lasts after the key is let go and through a menu, and the next press ends it. */
	private static void toggle(ClientGameTestContext context, TestDedicatedServerContext server, String what, Function<Options, KeyMapping> key, Runnable walk) {
		walk.run();
		context.getInput().pressKey(key);
		context.waitTicks(10);
		check(!doing(context, server, what), what + " stayed on with the feature off");
		Modules.SPRINT_TOGGLE.enabled.set(true);
		context.getInput().pressKey(key);
		context.waitTicks(20);
		check(doing(context, server, what), what + " did not stay on after one press");
		context.takeScreenshot("features-4-" + what + "-on");
		context.setScreen(() -> new MenuScreen(null));
		context.waitTicks(5);
		context.setScreen(() -> null);
		walk.run();
		context.waitTicks(20);
		check(doing(context, server, what), what + " was lost by opening the menu");
		context.getInput().pressKey(key);
		// The game itself finishes a sprint only when the player stops walking.
		context.getInput().releaseKey(o -> o.keyUp);
		context.waitTicks(10);
		walk.run();
		context.waitTicks(20);
		check(!doing(context, server, what), what + " did not stop after the second press");
		Modules.SPRINT_TOGGLE.enabled.set(false);
	}

	private static boolean doing(ClientGameTestContext context, TestDedicatedServerContext server, String what) {
		boolean sprint = what.equals("sprint");
		boolean client = context.computeOnClient(mc -> sprint ? mc.player.isSprinting() : mc.player.isShiftKeyDown());
		boolean seen = server.computeOnServer(s -> {
			var player = s.getPlayerList().getPlayers().getFirst();
			return sprint ? player.isSprinting() : player.isShiftKeyDown();
		});
		check(client == seen, what + ": the game says " + client + " and the server " + seen);
		return client;
	}

	/** Pretends that the test server has Hypixel's address. */
	private static void lock(ClientGameTestContext context) {
		Modules.FOOD.enabled.set(true);
		context.waitTicks(2);
		check(Modules.FOOD.on(), "food info should work on other servers");
		String real = context.computeOnClient(mc -> mc.getCurrentServer().ip);
		context.runOnClient(mc -> mc.getCurrentServer().ip = "mc.hypixel.net:25565");
		context.waitTicks(3);
		check(!Modules.FOOD.on() && Modules.FOOD.enabled.get(), "food info should be locked, and stay chosen");
		check(Modules.CROSSHAIR.lockedBy() == null, "the crosshair should not be locked");
		context.setScreen(() -> new MenuScreen(null));
		context.clickScreenButton("HUD");
		context.takeScreenshot("features-5-locked");
		context.setScreen(() -> null);
		context.takeScreenshot("features-5-locked-message");
		Modules.SERVER_LOCK.enabled.set(false);
		context.waitTicks(2);
		check(Modules.FOOD.on(), "turning the lock off should unlock it");
		Modules.SERVER_LOCK.enabled.set(true);
		context.runOnClient(mc -> mc.getCurrentServer().ip = real);
		context.waitTicks(2);
		check(Modules.FOOD.on(), "leaving the server should unlock it");
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
