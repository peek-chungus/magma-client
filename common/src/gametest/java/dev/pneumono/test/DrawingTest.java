package dev.pneumono.test;

import dev.pneumono.client.BackFaces;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.core.Module;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

import java.awt.image.BufferedImage;

/** Checks that "Faster drawing" leaves out faces and makes fewer throwaway things, and that items, pots and see-through things still look exactly the same. */
public final class DrawingTest implements FabricClientGameTest {
	private static final String[] ITEMS = {"diamond_sword", "chest", "slime_block", "red_stained_glass", "oak_stairs", "lantern", "shield", "trident",
			"player_head", "honey_block", "spyglass", "anvil", "glass_pane", "ice", "torch", "carved_pumpkin"};
	private static final int EMPTY_STANDS = 6;
	/** Turned, stretched and mirrored in one or all directions. */
	private static final String[] SHAPES = {
			"left_rotation:[0f,0f,0f,1f],scale:[1f,1f,1f]",
			"left_rotation:[0.36f,0.48f,0f,0.8f],scale:[1f,1f,1f]",
			"left_rotation:[0f,0.6f,0f,0.8f],scale:[-1f,1f,1f]",
			"left_rotation:[0.6f,0f,0.8f,0f],scale:[0.4f,1.6f,0.8f]",
			"left_rotation:[0f,0f,0.6f,0.8f],scale:[-1f,-1f,-1f]"};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		for (Module m : Modules.ALL) m.enabled.set(false);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			context.getInput().resizeWindow(854, 480);
			Chunks.waitFor(world);
			String[] setup = {"gamemode spectator @a", "fill -12 100 8 12 112 8 white_concrete", "fill -12 99 -4 12 99 8 stone"};
			for (String c : setup) command(world, c);
			context.runOnClient(mc -> mc.options.glintSpeed().set(0.0)); // A moving glint is never the same twice.
			for (int i = 0; i < ITEMS.length; i++) {
				for (int s = 0; s < SHAPES.length; s++) {
					String glint = (i + s) % 4 == 0 ? ",components:{\"minecraft:enchantment_glint_override\":true}" : "";
					command(world, "summon item_display " + (i - 7.5) + " " + (101 + s * 1.3) + " 4 {item:{id:\"minecraft:" + ITEMS[i] + "\",count:1" + glint
							+ "},transformation:{translation:[0f,0f,0f],right_rotation:[0f,0f,0f,1f]," + SHAPES[s] + "}}");
				}
			}
			for (int x = -6; x <= 6; x += 3) command(world, "setblock " + x + " 100 2 decorated_pot[facing=" + (x % 2 == 0 ? "north" : "east") + "]");
			// Nobody holds anything here, so nothing should be made ready for it.
			for (int i = 0; i < EMPTY_STANDS; i++) command(world, "summon armor_stand " + (i * 4 - 10) + " 100 1 {ShowArms:1b,NoGravity:1b,Rotation:[" + i * 30 + "f,0f]}");
			command(world, "summon armor_stand 0 100 0 {ShowArms:1b,NoGravity:1b,equipment:{mainhand:{id:\"minecraft:diamond_axe\",count:1},offhand:{id:\"minecraft:chest\",count:1},head:{id:\"minecraft:lime_stained_glass\",count:1}}}");
			// From the front, close by from below, from the side and from behind.
			String[] eyes = {"0 102 -7 0 0", "-3 100 2.5 -20 -35", "-9 104 1 -65 10", "3 102 7 160 0"};
			for (int i = 0; i < eyes.length; i++) {
				command(world, "tp @a " + eyes[i]);
				context.waitTicks(30);
				compare(context, "view-" + i);
				if (i == 0) countThrowaways(context);
			}
			// VulkanMod has no setting for this other way of drawing see-through things.
			if (!FabricLoader.getInstance().isModLoaded("vulkanmod")) {
				context.runOnClient(mc -> mc.options.improvedTransparency().set(true));
				context.waitTicks(40);
				compare(context, "improved-transparency");
				context.runOnClient(mc -> mc.options.improvedTransparency().set(false));
				context.waitTicks(20);
			}
			mustShow(context, world, "items", "kill @e[type=item_display]");
			mustShow(context, world, "pots", "fill -6 100 2 6 100 2 air");
			context.runOnClient(Air::check);
		} finally {
			for (Module m : Modules.ALL) m.enabled.reset();
			context.runOnClient(mc -> {
				mc.options.glintSpeed().set(0.5);
				mc.options.improvedTransparency().set(false);
			});
		}
	}

	/** Takes the same picture with the feature off and on, and checks that they match although faces were left out. */
	private static void compare(ClientGameTestContext context, String name) {
		BufferedImage off = shot(context, false, "drawing-" + name + "-off");
		int before = BackFaces.skipped;
		BufferedImage on = shot(context, true, "drawing-" + name + "-on");
		int skipped = BackFaces.skipped - before, different = Pictures.differences(on, off);
		PneumonoClient.LOGGER.info("Faster drawing, {}: {} faces left out, {} pixels different", name, skipped, different);
		if (different > 0) throw new AssertionError(name + " looks different with the feature: " + different + " pixels");
		if (skipped == 0 && !BackFaces.SHADERS) throw new AssertionError("no faces were left out in " + name);
	}

	/** Things that the game makes for one moment, which keeps Java busy with cleaning up. */
	private record Made(int rooms, int copies, int rotations, int faces) {}

	private static void countThrowaways(ClientGameTestContext context) {
		Made off = made(context, false), on = made(context, true);
		PneumonoClient.LOGGER.info("Throwaway things in one frame, normally: {}. With the feature: {}", off, on);
		if (on.rooms > off.rooms - 3 * EMPTY_STANDS) throw new AssertionError("there is still room for items that nobody holds");
		if (!PneumonoClient.MINECRAFT.contains("1.21.11")) return;
		if (off.copies < ITEMS.length || on.copies > 0) throw new AssertionError("the faces of items are still copied in every frame");
		if (FabricLoader.getInstance().isModLoaded("sodium")) return;
		if (off.rotations < EMPTY_STANDS || on.rotations > 1) throw new AssertionError("every part of a body still gets its own rotation");
		if (off.faces < 100 || on.faces > 0) throw new AssertionError("every face of an item still gets its own lists");
	}

	private static Made made(ClientGameTestContext context, boolean on) {
		context.runOnClient(mc -> {
			Modules.FAST_DRAWING.enabled.set(on);
			Work.watchFaces = true;
		});
		context.waitTicks(3);
		context.runOnClient(mc -> Work.reset());
		context.waitFor(mc -> Work.frames >= 5);
		return context.computeOnClient(mc -> {
			Work.watchFaces = false;
			return new Made(Work.rooms / Work.frames, Work.copies / Work.frames, Work.rotations / Work.frames, Work.faces / Work.frames);
		});
	}

	/** Two equal pictures prove nothing if a thing was missing from both, so this checks that removing it can be seen. */
	private static void mustShow(ClientGameTestContext context, TestSingleplayerContext world, String name, String remove) {
		BufferedImage with = shot(context, true, "drawing-" + name);
		command(world, remove);
		context.waitTicks(10);
		int different = Pictures.differences(with, shot(context, true, "drawing-no-" + name));
		if (different < 500) throw new AssertionError("the " + name + " were never on screen");
	}

	private static void command(TestSingleplayerContext world, String command) {
		world.getServer().runCommand(command);
	}

	private static BufferedImage shot(ClientGameTestContext context, boolean on, String name) {
		context.runOnClient(mc -> Modules.FAST_DRAWING.enabled.set(on));
		context.waitTicks(3);
		return Pictures.take(context, name);
	}
}
