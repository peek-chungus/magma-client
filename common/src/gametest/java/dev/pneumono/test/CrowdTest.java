package dev.pneumono.test;

import com.mojang.authlib.GameProfile;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.TickCache;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.Module;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Checks that "Smoother servers" saves work, and that the sidebar, the player list and the names over players still look exactly the same. */
public final class CrowdTest implements FabricClientGameTest {
	private static final int TICKS = 40;
	private static final int PLAYERS = 4, SIGNS = 3;
	private static final Item[] ICONS = {Items.DIAMOND_SWORD, Items.NETHERITE_PICKAXE, Items.BOW, Items.GOLDEN_APPLE, Items.DIAMOND_CHESTPLATE, Items.ENCHANTED_BOOK, Items.NETHER_STAR, Items.CLOCK, Items.COMPASS};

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
			Counts off = work(context, false), on = work(context, true);
			context.getInput().releaseKey(options -> options.keyPlayerList);
			icons(context, false);
			icons(context, true);
			PneumonoClient.LOGGER.info("In {} ticks, normally: {}. With the feature: {}", TICKS, off, on);
			// Too few frames per tick leave nothing to save, so a very slow machine cannot check this.
			if (off.tooFew() || on.tooFew()) {
				PneumonoClient.LOGGER.warn("Too slow to check how much work is saved");
			} else {
				if (on.sidebars > TICKS + 2) throw new AssertionError("the sidebar is still worked out every frame");
				if (on.playerLists > TICKS + 2) throw new AssertionError("the player list is still sorted every frame");
				if (on.sidebars == 0 || on.playerLists == 0) throw new AssertionError("the lists are never updated");
				if (off.icons >= off.frames) { // Not when another mod draws the icons in its own way.
					if (on.icons == 0) throw new AssertionError("enchanted icons stopped moving");
					if (on.icons > off.icons / 2) throw new AssertionError("enchanted icons are still redrawn every frame");
				}
			}
			names(context, world);
		} finally {
			TickCache.iconNanos = TickCache.ICON_NANOS;
			for (Module m : Modules.ALL) m.enabled.reset();
		}
	}

	/**
	 * At thousands of frames per second, nearly every frame shows icons that were drawn a while ago. This never draws them again, and
	 * none may be missing, in the hotbar and in a chest.
	 */
	private static void icons(ClientGameTestContext context, boolean chest) {
		String name = "crowd-icons-" + (chest ? "chest" : "hotbar");
		context.getInput().setCursorPos(1, 1);
		context.runOnClient(mc -> {
			TickCache.iconNanos = Long.MAX_VALUE;
			Inventory items = mc.player.getInventory();
			items.clearContent();
			if (chest) Game.setScreen(new ContainerScreen(ChestMenu.threeRows(0, items), items, Component.literal("Chest")));
		});
		BufferedImage empty = shot(context, true, name + "-empty");
		context.runOnClient(CrowdTest::fillHotbar);
		BufferedImage full = shot(context, true, name);
		int[] window = context.computeOnClient(mc -> new int[]{mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), (int) mc.getWindow().getGuiScale()});
		int scale = window[2], size = 16 * scale;
		for (int i = 0; i < ICONS.length; i++) {
			int x = window[0] / 2 + (chest ? -80 + 18 * i : -88 + 20 * i), y = chest ? (window[1] - 168) / 2 + 144 : window[1] - 19;
			int different = Pictures.differences(empty.getSubimage(x * scale, y * scale, size, size), full.getSubimage(x * scale, y * scale, size, size));
			if (different < size * size / 8) throw new AssertionError("the icon of " + ICONS[i] + " is missing in the " + (chest ? "chest" : "hotbar"));
		}
		context.runOnClient(mc -> Game.setScreen(null));
	}

	/** Players with a rank and their health, and signs in the air like in the lobby of a server. */
	private static void names(ClientGameTestContext context, TestSingleplayerContext world) {
		String[] setup = {"scoreboard objectives setdisplay sidebar", "scoreboard objectives add health dummy {\"text\":\"HP\",\"color\":\"red\"}",
				"scoreboard objectives setdisplay below_name health", "gamemode spectator @a", "fill -8 99 -8 8 99 8 stone", "fill -8 100 6 8 108 6 white_concrete",
				// Hides the arms, because they never hold still.
				"fill -8 100 2 8 100 2 stone", "fill -8 101 2 8 101 2 smooth_stone_slab", "tp @a 0 100 -3 0 -8"};
		for (String c : setup) command(world, c);
		for (int i = 0; i < PLAYERS; i++) {
			command(world, "team join t" + i + " Walker" + i);
			command(world, "scoreboard players set Walker" + i + " health " + (10 + i));
		}
		for (int i = 0; i < SIGNS; i++) command(world, "summon armor_stand " + (i * 3 - 3) + " 103 4 {Marker:1b,Invisible:1b,NoGravity:1b,CustomNameVisible:1b,CustomName:{\"text\":\"Sign " + i + "\",\"color\":\"aqua\"}}");
		context.runOnClient(CrowdTest::addWalkers);
		context.waitTicks(40);
		BufferedImage before = compare(context, "names");
		Counts off = work(context, false), on = work(context, true);
		PneumonoClient.LOGGER.info("Names over {} players and {} signs in {} ticks, normally: {}. With the feature: {}", PLAYERS, SIGNS, TICKS, off, on);
		if (off.names < (PLAYERS + SIGNS) * (off.frames - 2) || off.scores < PLAYERS * (off.frames - 2)) throw new AssertionError("this does not count the names");
		if (on.names == 0 || on.scores == 0) throw new AssertionError("the names are never updated");
		if (!off.tooFew() && !on.tooFew()) {
			if (on.names > (PLAYERS + SIGNS) * (TICKS + 2)) throw new AssertionError("the names are still put together every frame");
			if (on.scores > PLAYERS * (TICKS + 2)) throw new AssertionError("the texts below the names are still put together every frame");
		}
		String[] changes = {"scoreboard players set Walker1 health 3", "team modify t2 prefix {\"text\":\"[VIP] \",\"color\":\"gold\"}", "data merge entity @e[type=armor_stand,limit=1] {CustomName:\"Closed\"}"};
		for (int i = 0; i < changes.length; i++) {
			command(world, changes[i]);
			context.waitTicks(5);
			BufferedImage after = compare(context, "names-changed-" + i);
			if (Pictures.differences(before, after) == 0) throw new AssertionError("this is not shown: " + changes[i]);
			before = after;
		}
	}

	/** Only the client knows them, so they stand still. */
	private static void addWalkers(Minecraft mc) {
		for (int i = 0; i < PLAYERS; i++) {
			RemotePlayer player = new RemotePlayer(mc.level, new GameProfile(new UUID(9, i), "Walker" + i));
			player.setId(2_000_000 + i);
			player.setPos(i * 3 - 4.5, 100, 3.5);
			player.setOldPosAndRot();
			mc.level.addEntity(player);
		}
	}

	private static void command(TestSingleplayerContext world, String command) {
		world.getServer().runCommand(command);
	}

	/** What was done in a while. */
	private record Counts(int sidebars, int playerLists, int icons, int names, int scores, int frames) {
		boolean tooFew() {
			return frames < TICKS * 1.5;
		}
	}

	private static Counts work(ClientGameTestContext context, boolean on) {
		context.runOnClient(mc -> Modules.CROWDS.enabled.set(on));
		context.waitTicks(5);
		context.runOnClient(mc -> Work.reset());
		context.waitTicks(TICKS);
		return context.computeOnClient(mc -> new Counts(Work.sidebar, Work.playerList, Work.icons, Work.names, Work.scores, Work.frames));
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

	/** The first seven get a glint. ImmediatelyFast draws icons with a glint in its own way from three kinds on. */
	private static void fillHotbar(Minecraft mc) {
		for (int i = 0; i < ICONS.length; i++) {
			ItemStack stack = new ItemStack(ICONS[i]);
			if (i < 7) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			mc.player.getInventory().setItem(i, stack);
		}
	}
}
