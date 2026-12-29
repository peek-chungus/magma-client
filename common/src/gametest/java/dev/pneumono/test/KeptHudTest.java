package dev.pneumono.test;

import dev.pneumono.client.KeptHud;
import dev.pneumono.client.Modules;
import dev.pneumono.client.OtherHuds;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.gui.MenuScreen;
import dev.pneumono.client.platform.Game;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Checks that a frame that shows the last HUD again looks like one with a new HUD, and that everything that makes the last one wrong brings a new one. */
public final class KeptHudTest implements FabricClientGameTest {
	/** So long that only a game tick or something new on the screen ends it, however slow this computer is. */
	private static final long LONG = 60_000_000_000L;
	private static final Identifier PICTURE = Identifier.fromNamespaceAndPath("pneumono-gametest", "picture");
	private static final String[] SETUP = {"gamemode survival @a", "time set day", "weather clear", "item replace entity @a hotbar.0 with diamond_sword", "item replace entity @a hotbar.1 with chest 12",
			"item replace entity @a hotbar.4 with lime_stained_glass 64", "effect give @a poison 1 0", "effect give @a jump_boost infinite 1", "damage @a 5",
			"scoreboard objectives add points dummy", "scoreboard objectives setdisplay sidebar points", "scoreboard players set Somebody points 12",
			"bossbar add test \"A boss\"", "bossbar set test players @a", "bossbar set test value 40"};
	private static boolean pictureOn;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested() || PneumonoClient.BASELINE) return;
		boolean edge = context.computeOnClient(mc -> mc.options.vignette().get());
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Chunks.waitFor(world);
			for (String command : SETUP) world.getServer().runCommand(command);
			context.runOnClient(mc -> {
				Still.on = true;
				if (!KeptHud.on()) throw new AssertionError("The last HUD is never shown again, because these add to it: " + OtherHuds.look());
				Frames.onHud(PICTURE, () -> pictureOn ? PICTURE : null);
			});
			context.waitTicks(60);
			looksTheSame(context, "plain");
			context.runOnClient(KeptHudTest::newWhenNeeded);
			context.waitTicks(3);
			// The game's own frames, with a HUD that changes all the time and menus in between.
			int before = context.computeOnClient(mc -> {
				KeptHud.nanos = LONG;
				return KeptHud.repeated;
			});
			for (int i = 0; i < 12; i++) {
				world.getServer().runCommand(i % 3 == 0 ? "title @a actionbar \"Line " + i + "\"" : i % 3 == 1 ? "bossbar set test value " + i * 7 : "say Hello " + i);
				if (i == 5 || i == 8) context.runOnClient(mc -> Game.setScreen(new MenuScreen(null)));
				context.waitTicks(5);
				if (i == 5 || i == 8) context.runOnClient(mc -> Game.setScreen(null));
				if (i == 6) context.getInput().resizeWindow(700, 500);
			}
			context.getInput().resizeWindow(854, 480);
			context.waitTicks(3);
			PneumonoClient.LOGGER.info("Kept HUD: {} of the game's own frames showed the last one again", KeptHud.repeated - before);
			looksTheSame(context, "after-changes");
			CompletableFuture<?> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
			context.waitFor(mc -> reload.isDone() && !Game.loading(), 6000);
			Chunks.waitFor(world);
			context.waitTicks(60); // Land far away still comes in for a while.
			looksTheSame(context, "after-reload");
			context.runOnClient(mc -> {
				Modules.FAST_DRAWING.enabled.set(false);
				KeptHud.nanos = LONG;
				Frames.draw(mc);
				mustBeNew(mc, "the feature is off");
				Modules.FAST_DRAWING.enabled.reset();
			});
			context.runOnClient(mc -> foundOnTheHud());
			for (LateHud.Place place : LateHud.Place.values()) neverFlickers(context, place);
		} finally {
			context.runOnClient(mc -> {
				Still.on = false;
				LateHud.place = null;
				mc.options.vignette().set(edge);
				OtherHuds.forget();
				KeptHud.nanos = KeptHud.NANOS;
				Modules.FAST_DRAWING.enabled.reset();
			});
		}
	}

	/** Draws a new HUD, the same one again, and one that is new again. In between, the player takes another item, which only the last one may show. */
	private static void looksTheSame(ClientGameTestContext context, String name) {
		record Shots(CompletableFuture<BufferedImage> made, CompletableFuture<BufferedImage> again, CompletableFuture<BufferedImage> next) {}
		Shots shots = context.computeOnClient(mc -> {
			int slot = mc.player.getInventory().getSelectedSlot();
			KeptHud.nanos = 0;
			mustBeNew(mc, "it was not made just now");
			CompletableFuture<BufferedImage> made = picture(mc, "kept-hud-" + name + "-new");
			mc.player.getInventory().setSelectedSlot((slot + 4) % 9);
			KeptHud.nanos = LONG;
			for (int i = 0; i < 3; i++) mustBeOld(mc);
			CompletableFuture<BufferedImage> again = picture(mc, "kept-hud-" + name + "-again");
			KeptHud.nanos = 0;
			mustBeNew(mc, "it is too old");
			CompletableFuture<BufferedImage> next = picture(mc, "kept-hud-" + name + "-next");
			mc.player.getInventory().setSelectedSlot(slot);
			return new Shots(made, again, next);
		});
		context.waitFor(mc -> shots.made.isDone() && shots.again.isDone() && shots.next.isDone(), 200);
		int wrong = Pictures.differences(shots.made.join(), shots.again.join()), changed = Pictures.differences(shots.again.join(), shots.next.join());
		PneumonoClient.LOGGER.info("Kept HUD, {}: {} pixels wrong, {} pixels changed with a new one", name, wrong, changed);
		if (wrong > 0) throw new AssertionError(name + ": the last HUD looks different when it is shown again");
		if (changed < 50) throw new AssertionError(name + ": the new HUD does not show the other item");
	}

	private static void newWhenNeeded(Minecraft mc) {
		KeptHud.nanos = 0;
		Frames.draw(mc);
		KeptHud.nanos = LONG;
		mustBeOld(mc);
		int scale = mc.getWindow().getGuiScale();
		mc.getWindow().setGuiScale(scale == 1 ? 2 : 1);
		mustBeNew(mc, "it has another size");
		mustBeOld(mc);
		mc.getWindow().setGuiScale(scale);
		mustBeNew(mc, "it has another size again");
		mustBeOld(mc);
		Game.setScreen(new MenuScreen(null));
		mustBeNew(mc, "a menu is open");
		mustBeNew(mc, "a menu is still open");
		Game.setScreen(null);
		mustBeNew(mc, "the menu was in the last picture");
		mustBeOld(mc);
		pictureOn = true;
		Frames.makePicture(mc, PICTURE);
		KeptHud.nanos = 0;
		Frames.draw(mc);
		KeptHud.nanos = LONG;
		mustBeOld(mc);
		Frames.makePicture(mc, PICTURE);
		mustBeNew(mc, "a picture on it is gone");
		mustBeOld(mc);
		pictureOn = false;
		Frames.removePicture(mc, PICTURE);
		mustBeNew(mc, "a picture on it is gone for good");
		mustBeOld(mc);
	}

	private static void mustBeOld(Minecraft mc) {
		int before = KeptHud.repeated;
		Frames.draw(mc);
		if (KeptHud.repeated != before + 1) throw new AssertionError("The HUD was worked out again although nothing changed");
	}

	private static void mustBeNew(Minecraft mc, String why) {
		int before = KeptHud.repeated;
		Frames.draw(mc);
		if (KeptHud.repeated != before) throw new AssertionError("The last HUD was shown again although " + why);
	}

	/** Whatever another mod adds has to be noticed. Java's own name for the class of this one is as strange as any. */
	private static void foundOnTheHud() {
		Identifier id = Identifier.fromNamespaceAndPath("pneumono-gametest", "stranger");
		HudElementRegistry.addLast(id, (HudElement) Proxy.newProxyInstance(KeptHudTest.class.getClassLoader(), new Class<?>[] {HudElement.class}, (proxy, method, args) -> null));
		if (OtherHuds.look().size() != 1) throw new AssertionError("Another mod's part of the HUD was not noticed: " + OtherHuds.look());
		HudElementRegistry.removeElement(id);
		if (!OtherHuds.look().isEmpty()) throw new AssertionError("It is gone, but still counts: " + OtherHuds.look());
	}

	/** What another mod adds has to be there in every frame, also in the first one where that is noticed. */
	private static void neverFlickers(ClientGameTestContext context, LateHud.Place place) {
		record Shots(CompletableFuture<BufferedImage> without, CompletableFuture<BufferedImage> first, CompletableFuture<BufferedImage> second) {}
		String name = "kept-hud-" + place.name().toLowerCase(Locale.ROOT).replace('_', '-');
		Shots shots = context.computeOnClient(mc -> {
			// It darkens the whole screen a bit, and so also what is added before it.
			mc.options.vignette().set(false);
			KeptHud.nanos = 0;
			mustBeNew(mc, "it was not made just now");
			CompletableFuture<BufferedImage> without = picture(mc, name + "-without");
			KeptHud.nanos = LONG;
			mustBeOld(mc);
			LateHud.place = place;
			mustBeOld(mc);
			CompletableFuture<BufferedImage> first = picture(mc, name + "-first");
			mustBeNew(mc, "another mod adds to it");
			mustBeNew(mc, "another mod still adds to it");
			CompletableFuture<BufferedImage> second = picture(mc, name + "-second");
			LateHud.place = null;
			OtherHuds.forget();
			return new Shots(without, first, second);
		});
		context.waitFor(mc -> shots.without.isDone() && shots.first.isDone() && shots.second.isDone(), 200);
		int added = Pictures.differences(late(shots.without), late(shots.first)), wrong = Pictures.differences(late(shots.first), late(shots.second));
		PneumonoClient.LOGGER.info("Kept HUD, something from another mod, {}: {} pixels of it, {} pixels wrong", place, added, wrong);
		if (added < 500) throw new AssertionError("What another mod adds is missing in the frame where it is noticed: " + place);
		if (wrong > 0) throw new AssertionError("What another mod adds looks different in the frame where it is noticed: " + place);
	}

	/** Where {@link LateHud} draws. Elsewhere, a new HUD can show other numbers, like the FPS. */
	private static BufferedImage late(CompletableFuture<BufferedImage> picture) {
		return picture.join().getSubimage(76, 76, 72, 72);
	}

	private static CompletableFuture<BufferedImage> picture(Minecraft mc, String name) {
		return Pictures.drawn(mc).thenApply(picture -> {
			Pictures.save(picture, name);
			return picture;
		});
	}
}
