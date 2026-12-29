package dev.pneumono.test;

import com.mojang.authlib.GameProfile;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.TickCache;
import dev.pneumono.core.Module;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Checks that "Smoother servers" saves work, and that the sidebar and player list still look exactly the same. */
public final class CrowdTest implements FabricClientGameTest {
	private static final int TICKS = 40;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		for (Module m : Modules.ALL) m.enabled.set(false);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Chunks.waitFor(world);
			// An earlier test may have left a big window, where a slow computer draws too few frames to compare.
			context.getInput().resizeWindow(854, 480);
			context.runOnClient(mc -> mc.options.framerateLimit().set(260));
			command(world, "scoreboard objectives add side dummy {\"text\":\"MINIGAMES\",\"color\":\"yellow\"}");
			for (int i = 0; i < 15; i++) {
				command(world, "team add t" + i);
				command(world, "team modify t" + i + " prefix {\"text\":\"Players: \",\"color\":\"green\"}");
				command(world, "team join t" + i + " line" + i);
				command(world, "scoreboard players set line" + i + " side " + i);
			}
			command(world, "scoreboard objectives setdisplay sidebar side");
			context.runOnClient(CrowdTest::addPlayers);
			context.waitTicks(20);
			BufferedImage before = compare(context, "sidebar");
			context.getInput().holdKey(options -> options.keyPlayerList);
			compare(context, "players");
			context.getInput().releaseKey(options -> options.keyPlayerList);

			context.runOnClient(mc -> Modules.CROWDS.enabled.set(true));
			command(world, "scoreboard players set line3 side 99");
			command(world, "team modify t5 prefix {\"text\":\"Changed: \",\"color\":\"red\"}");
			context.waitTicks(5);
			if (Pictures.differences(before, compare(context, "sidebar-changed")) == 0) throw new AssertionError("a changed score is not shown");

			context.getInput().holdKey(options -> options.keyPlayerList);
			context.runOnClient(mc -> {
				fillHotbar(mc);
				TickCache.iconNanos = 200_000_000;
			});
			int[] off = work(context, false), on = work(context, true);
			context.getInput().releaseKey(options -> options.keyPlayerList);
			// Between two redraws the icons must stay on screen.
			context.runOnClient(mc -> TickCache.iconNanos = Long.MAX_VALUE);
			BufferedImage kept = shot(context, true, "crowd-icons-kept");
			context.runOnClient(mc -> mc.player.getInventory().clearContent());
			if (Pictures.differences(kept, shot(context, true, "crowd-icons-gone")) < 500) throw new AssertionError("enchanted icons disappeared");
			PneumonoClient.LOGGER.info("In {} ticks, normally: {} sidebars, {} player lists, {} icons in {} frames. With the feature: {}, {}, {} in {}",
					TICKS, off[0], off[1], off[2], off[3], on[0], on[1], on[2], on[3]);
			// Too few frames per tick leave nothing to save, so a very slow machine cannot check this.
			if (off[3] < TICKS * 1.5 || on[3] < TICKS * 1.5) {
				PneumonoClient.LOGGER.warn("Too slow to check how much work is saved");
				return;
			}
			if (on[0] > TICKS + 2) throw new AssertionError("the sidebar is still worked out every frame");
			if (on[1] > TICKS + 2) throw new AssertionError("the player list is still sorted every frame");
			if (on[0] == 0 || on[1] == 0) throw new AssertionError("the lists are never updated");
			if (off[2] >= off[3]) { // Not when another mod draws the icons in its own way.
				if (on[2] == 0) throw new AssertionError("enchanted icons stopped moving");
				if (on[2] > off[2] / 2) throw new AssertionError("enchanted icons are still redrawn every frame");
			}
		} finally {
			TickCache.iconNanos = TickCache.ICON_NANOS;
			for (Module m : Modules.ALL) m.enabled.reset();
		}
	}

	private static void command(TestSingleplayerContext world, String command) {
		world.getServer().runCommand(command);
	}

	private static int[] work(ClientGameTestContext context, boolean on) {
		context.runOnClient(mc -> Modules.CROWDS.enabled.set(on));
		context.waitTicks(5);
		context.runOnClient(mc -> Work.reset());
		context.waitTicks(TICKS);
		return context.computeOnClient(mc -> new int[]{Work.sidebar, Work.playerList, Work.icons, Work.frames});
	}

	private static BufferedImage shot(ClientGameTestContext context, boolean on, String name) {
		context.runOnClient(mc -> Modules.CROWDS.enabled.set(on));
		context.waitTicks(3);
		return Pictures.take(context, name);
	}

	/** Takes the same picture with the feature on and off, and checks that they match. */
	static BufferedImage compare(ClientGameTestContext context, String name) {
		BufferedImage on = shot(context, true, "crowd-" + name + "-on"), off = shot(context, false, "crowd-" + name + "-off");
		int different = Pictures.differences(on, off);
		if (different > 0) throw new AssertionError(name + " looks different with the feature: " + different + " pixels");
		return on;
	}

	/** There is no way to fill the player list from a test world, so this adds entries the way the server's packet would. */
	@SuppressWarnings("unchecked")
	private static void addPlayers(Minecraft mc) {
		try {
			Field all = ClientPacketListener.class.getDeclaredField("playerInfoMap"), listed = ClientPacketListener.class.getDeclaredField("listedPlayers");
			all.setAccessible(true);
			listed.setAccessible(true);
			for (int i = 0; i < 79; i++) {
				GameProfile profile = new GameProfile(new UUID(7, i), "CrowdPlayer" + i);
				PlayerInfo info = new PlayerInfo(profile, false);
				((Map<UUID, PlayerInfo>) all.get(mc.getConnection())).put(profile.id(), info);
				((Set<PlayerInfo>) listed.get(mc.getConnection())).add(info);
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void fillHotbar(Minecraft mc) {
		for (int i = 0; i < 9; i++) {
			ItemStack stack = new ItemStack(i % 2 == 0 ? Items.DIAMOND_SWORD : Items.DIAMOND_CHESTPLATE);
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			mc.player.getInventory().setItem(i, stack);
		}
	}
}
