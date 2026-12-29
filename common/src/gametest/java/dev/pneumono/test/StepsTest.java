package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.hud.HudItem;
import dev.pneumono.client.platform.Game;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** Draws the same moment with the steps of a frame in the game's own order and in ours. Not a single pixel may be different. */
public final class StepsTest implements FabricClientGameTest {
	private static final String[] SETUP = {"gamemode survival @a", "time set 1000", "weather clear", "difficulty hard", "gamerule advance_time false",
			"fill -12 99 -8 12 99 24 stone", "fill -11 98 4 -5 98 12 stone", "fill -11 99 4 -5 99 12 water", "fill 3 100 12 8 104 12 red_stained_glass", "fill 3 100 14 8 104 14 blue_stained_glass",
			"setblock 0 100 9 campfire", "setblock 2 100 9 oak_sign", "setblock -2 100 9 chest", "setblock 9 100 9 end_portal", "setblock 10 100 6 enchanting_table", "setblock 6 100 7 decorated_pot",
			"summon pig 0 100 5 {NoAI:1b,Silent:1b,Rotation:[130f,0f]}", "summon sheep 4 100 6 {NoAI:1b,Silent:1b}", "summon creeper -3 100 6 {NoAI:1b,Silent:1b,PersistenceRequired:1b}",
			"summon armor_stand 2 100 4 {ShowArms:1b,equipment:{head:{id:\"minecraft:diamond_helmet\",count:1,components:{\"minecraft:enchantment_glint_override\":true}},chest:{id:\"minecraft:diamond_chestplate\",count:1}}}",
			"summon item_frame 5 101 11 {Facing:2b,Item:{id:\"minecraft:clock\",count:1}}", "summon item 1 100 3 {Item:{id:\"minecraft:diamond\",count:9},PickupDelay:32767,Age:-32768,NoGravity:1b}",
			"item replace entity @a hotbar.0 with diamond_sword", "item replace entity @a hotbar.1 with chest 12", "item replace entity @a hotbar.2 with compass", "item replace entity @a hotbar.4 with lime_stained_glass 64",
			"item replace entity @a weapon.offhand with shield", "tp @a 0 100 -3 0 5"};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested() || !Steps.here()) return;
		List<String> wrong = new ArrayList<>();
		context.runOnClient(mc -> {
			Steps.still(mc, true);
			still(true);
			Game.setScreen(new TitleScreen());
		});
		context.waitTicks(10);
		compare(context, wrong, "title", 9);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			context.getInput().resizeWindow(854, 480);
			Chunks.waitFor(world);
			for (String command : SETUP) world.getServer().runCommand(command);
			context.waitTicks(60);
			context.runOnClient(mc -> Still.on = true);
			world.getServer().runCommand("tick freeze");
			context.waitTicks(20);
			// Copies and the sky, then the world, the hand and the HUD
			compare(context, wrong, "ordinary", 2);
			world.getServer().runCommand("tick unfreeze");
			world.getServer().runCommand("summon oak_boat -8 100 8");
			world.getServer().runCommand("item replace entity @a hotbar.0 with diamond_sword[enchantment_glint_override=true]");
			context.waitTicks(40);
			world.getServer().runCommand("tick freeze");
			context.waitTicks(20);
			// Two pictures need the copies and are needed for the world and the HUD: the moving icon of the sword, and where the boat keeps the water out
			compare(context, wrong, "survival", 3);
			world.getServer().runCommand("tick unfreeze");
			world.getServer().runCommand("data merge entity @e[type=pig,limit=1] {Glowing:1b}");
			context.waitTicks(10);
			world.getServer().runCommand("tick freeze");
			context.waitTicks(20);
			// What glows is drawn into a picture of its own, that one gets blurred, and then it is put on top of the world
			compare(context, wrong, "glowing", 4 + Steps.OUTLINE);
			for (String option : Steps.options()) {
				context.runOnClient(mc -> Steps.set(mc, option, true));
				context.waitTicks(40);
				compare(context, wrong, option, 12);
				context.runOnClient(mc -> Steps.set(mc, option, false));
			}
			context.waitTicks(40);
			menu(context, wrong, "inventory", mc -> new InventoryScreen(mc.player));
			menu(context, wrong, "pause", mc -> new PauseScreen(true));
			context.getInput().resizeWindow(700, 500);
			compare(context, wrong, "other-size", 4 + Steps.OUTLINE);
			context.getInput().resizeWindow(854, 480);
			world.getServer().runCommand("gamemode spectator @a");
			world.getServer().runCommand("tick unfreeze");
			context.waitTicks(10);
			world.getServer().runCommand("spectate @e[type=creeper,limit=1] @p");
			context.waitTicks(20);
			world.getServer().runCommand("tick freeze");
			context.waitTicks(20);
			compare(context, wrong, "through-a-creeper", 12);
		} finally {
			context.runOnClient(mc -> {
				Still.on = false;
				Steps.still(mc, false);
				still(false);
				Steps.on(true);
			});
		}
		if (!wrong.isEmpty()) throw new AssertionError("Different with our order: " + wrong);
	}

	/** Our own things that change from frame to frame. */
	private static void still(boolean still) {
		Modules.LOOK.moving.set(!still);
		for (HudItem hud : Modules.HUD) {
			if (hud.id.equals("fps")) hud.enabled.set(!still);
		}
	}

	private static void menu(ClientGameTestContext context, List<String> wrong, String name, Function<Minecraft, Screen> screen) {
		context.runOnClient(mc -> Game.setScreen(screen.apply(mc)));
		context.waitTicks(5);
		compare(context, wrong, name, 14);
		context.runOnClient(mc -> Game.setScreen(null));
	}

	/** @param most how many stops a frame may have */
	private static void compare(ClientGameTestContext context, List<String> wrong, String name, int most) {
		record Shots(CompletableFuture<BufferedImage> off, CompletableFuture<BufferedImage> on, CompletableFuture<BufferedImage> again, int stops) {}
		Shots shots = context.computeOnClient(mc -> {
			// They slide in by the clock
			Overlay.clearPopups(mc);
			CompletableFuture<BufferedImage> off = shot(mc, false), on = shot(mc, true);
			int before = Steps.stops();
			Frames.draw(mc);
			return new Shots(off, on, shot(mc, false), Steps.stops() - before);
		});
		context.waitFor(mc -> shots.off.isDone() && shots.on.isDone() && shots.again.isDone(), 200);
		Pictures.save(shots.off.join(), "steps-" + name + "-off");
		Pictures.save(shots.on.join(), "steps-" + name + "-on");
		int different = count(shots.off.join(), shots.on.join()), always = count(shots.off.join(), shots.again.join());
		PneumonoClient.LOGGER.info("Steps, {}: {} pixels different, {} of them also without us. {} stops", name, different, always, shots.stops);
		if (different > 0) wrong.add(name + " (" + different + " pixels, and " + always + " also change without us)");
		if (shots.stops == 0 || shots.stops > most) wrong.add(name + " (" + shots.stops + " stops)");
	}

	private static CompletableFuture<BufferedImage> shot(Minecraft mc, boolean on) {
		Steps.on(on);
		for (int i = 0; i < 2; i++) Frames.draw(mc);
		return Pictures.drawn(mc);
	}

	private static int count(BufferedImage a, BufferedImage b) {
		int count = 0;
		for (int y = 0; y < a.getHeight(); y++) {
			for (int x = 0; x < a.getWidth(); x++) {
				if (a.getRGB(x, y) != b.getRGB(x, y)) count++;
			}
		}
		return count;
	}
}
