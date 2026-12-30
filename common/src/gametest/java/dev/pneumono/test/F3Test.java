package dev.pneumono.test;

import dev.pneumono.client.DebugText;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.hud.HudItem;
import dev.pneumono.client.hud.HudRenderer;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.HudLayout;
import dev.pneumono.core.Module;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;

import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Checks that "Faster drawing" puts the lines of the F3 screen together only once per tick, and that they are the lines of the game. */
public final class F3Test implements FabricClientGameTest {
	/** Something on the screen: the words of a text, or the kind of a box. */
	record Piece(String what, int x, int y, int color) {
		/** Numbers like the free memory are different each time, and can move the texts next to them. */
		private String steady() {
			return what.replaceAll("-?\\d+([.,]\\d+)?", "#") + " " + color;
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		for (Module m : Modules.ALL) m.enabled.set(false);
		int scale = context.computeOnClient(mc -> mc.options.guiScale().get());
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			context.getInput().resizeWindow(1280, 960);
			context.runOnClient(mc -> mc.options.guiScale().set(1)); // Or not all lines have room.
			Chunks.waitFor(world);
			world.getServer().runCommand("gamemode creative @a");
			context.runOnClient(F3::all);
			context.waitTicks(40);
			// The game counts things in the background, so a line can change between two looks.
			String wrong = "";
			for (int i = 0; i < 5 && wrong != null; i++) {
				context.waitTicks(3);
				wrong = context.computeOnClient(F3Test::compare);
				if (wrong != null) PneumonoClient.LOGGER.info("F3: {}", wrong);
			}
			if (wrong != null) throw new AssertionError(wrong);
			// The lines that a player gets who only presses F3.
			context.runOnClient(mc -> {
				F3.reset(mc);
				mc.debugEntries.setOverlayVisible(true);
			});
			for (boolean on : new boolean[] {false, true}) {
				context.runOnClient(mc -> Modules.FAST_DRAWING.enabled.set(on));
				context.waitTicks(5);
				Pictures.take(context, "f3-" + (on ? "on" : "off"));
			}
			pinned(context);
		} finally {
			context.runOnClient(F3::reset);
			context.runOnClient(mc -> mc.options.guiScale().set(scale));
			for (Module m : Modules.ALL) m.enabled.reset();
		}
	}

	/** Lines that the player keeps on the screen start in the same corner as our boxes, which make room for them. */
	private static void pinned(ClientGameTestContext context) {
		HudItem fps = Modules.HUD.getFirst();
		fps.enabled.set(true);
		for (int scale : new int[] {1, 3}) {
			for (boolean on : new boolean[] {false, true}) {
				context.runOnClient(mc -> {
					F3.reset(mc);
					mc.options.guiScale().set(scale);
					Modules.FAST_DRAWING.enabled.set(on);
				});
				context.waitTicks(80);
				check(context.computeOnClient(mc -> HudRenderer.OWN.box(fps).x() == 4 && HudRenderer.OWN.box(fps).y() == 4), "the FPS box is not in its corner without the lines");
				context.runOnClient(mc -> F3.pin(mc, Set.of("fps", "tps", "memory", "player_position")));
				context.waitTicks(5);
				context.takeScreenshot("f3-pinned-" + scale + (on ? "-on" : "-off"));
				context.runOnClient(mc -> {
					List<Rectangle> lines = F3.pieces(mc).stream().map(F3Test::area).filter(Objects::nonNull).toList();
					check(lines.stream().anyMatch(l -> l.x < 5) && lines.stream().anyMatch(l -> l.x > 5), "the pinned lines are not on both sides, so this tests nothing: " + lines);
					HudLayout.Box box = HudRenderer.OWN.box(fps);
					float unit = Game.uiScale();
					Rectangle2D ours = new Rectangle2D.Float(box.x() * unit, box.y() * unit, box.width() * unit, box.height() * unit);
					check(lines.stream().noneMatch(ours::intersects), "the FPS box at " + ours + " is on a pinned line: " + lines);
				});
			}
		}
		fps.enabled.set(false);
	}

	/** The place of a box, or null for a text. */
	private static Rectangle area(Piece piece) {
		if (!piece.what.startsWith("box of ")) return null;
		String[] size = piece.what.substring(7).split(" x ");
		return new Rectangle(piece.x, piece.y, Integer.parseInt(size[0]), Integer.parseInt(size[1]));
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}

	/** What is wrong, or null. */
	private static String compare(Minecraft mc) {
		Modules.FAST_DRAWING.enabled.set(false);
		List<Piece> normal = F3.pieces(mc);
		int asked = DebugText.asked, measured = DebugText.measured;
		Modules.FAST_DRAWING.enabled.set(true);
		List<Piece> first = F3.pieces(mc);
		asked = DebugText.asked - asked;
		measured = DebugText.measured - measured;
		int askedAgain = DebugText.asked, measuredAgain = DebugText.measured;
		List<Piece> second = F3.pieces(mc);
		askedAgain = DebugText.asked - askedAgain;
		measuredAgain = DebugText.measured - measuredAgain;
		Modules.FAST_DRAWING.enabled.set(false);
		PneumonoClient.LOGGER.info("F3: {} texts and boxes. The first picture of a tick asks {} entries and measures {} texts, and the second {} and {}", normal.size(), asked, measured, askedAgain, measuredAgain);
		if (normal.size() < 60) throw new AssertionError("most of the F3 screen is missing: " + normal);
		if (asked < 20 || measured < 60) throw new AssertionError("the game still does it all itself");
		if (askedAgain > 0) throw new AssertionError("the lines are put together again in every picture");
		if (measuredAgain > 0) throw new AssertionError("the lines are measured again in every picture");
		if (!first.equals(second)) throw new AssertionError("the second picture of a tick is not like the first: " + second + ", not " + first);
		for (int i = 0; i < Math.min(normal.size(), first.size()); i++) {
			if (!normal.get(i).steady().equals(first.get(i).steady())) return first.get(i) + ", not " + normal.get(i);
		}
		return normal.size() == first.size() ? null : first.size() + " texts and boxes, not " + normal.size();
	}
}
