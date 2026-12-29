package dev.pneumono.client;

import dev.pneumono.client.mixin.CreativeModeTabAccess;
import dev.pneumono.client.platform.Game;
import dev.pneumono.client.platform.Pipelines;
import dev.pneumono.core.FrameBudget;
import dev.pneumono.core.HelperThreads;
import dev.pneumono.core.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Util;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Does slow work before it is needed, or a bit of it in each frame, so that the picture does not have to wait for it. */
public final class FewerFreezes extends Module {
	private final FrameBudget light = new FrameBudget(8, 250_000, 5_000_000);
	/** Tabs of the creative inventory that are still empty, what they get filled with, and the last world this was done for. */
	private final Queue<CreativeModeTab> emptyTabs = new ArrayDeque<>();
	private CreativeModeTab.ItemDisplayParameters tabContents;
	private HolderLookup.Provider tabsDone;
	private boolean searchWaits;
	private CompletableFuture<Void> tabPractice;

	FewerFreezes() {
		super("fewer_freezes", "Fewer freezes", "Loads menus, mobs and clouds in the background and new chunks bit by bit, so the picture keeps moving", Category.PERFORMANCE, true);
	}

	void tick(Minecraft minecraft) {
		// This is the thread that draws the picture. Behind a loading screen it only matters how fast the others are.
		if (spreads() && !Game.loading()) HelperThreads.OF_THE_GAME.comeAfter(Thread.currentThread().getPriority());
		else HelperThreads.OF_THE_GAME.release();
		Pipelines.tick();
		if (!on()) return;
		// Waits for the title screen, so that the game does not start any later because of this
		if (!Game.loading()) Preload.start();
		if (minecraft.player != null && !loadingWorld() && Frames.calm()) fillCreativeTab(minecraft, minecraft.player);
	}

	/** Behind a loading screen it only matters how fast the work gets done. */
	public boolean spreads() {
		return on() && !loadingWorld();
	}

	private static boolean loadingWorld() {
		return Game.screen() instanceof LevelLoadingScreen;
	}

	/**
	 * The first time the creative inventory opens in a world, it makes every item in the game, which stops the picture for up to
	 * 0.1 s. This makes the items of a tab or two in each tick, so that the inventory finds them ready. Players who are not in
	 * creative mode and can't use the command for it don't need them.
	 */
	private void fillCreativeTab(Minecraft minecraft, LocalPlayer player) {
		HolderLookup.Provider world = player.level().registryAccess();
		if (world == tabsDone) return;
		boolean commands = player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
		if (!commands && !player.hasInfiniteMaterials()) return;
		if (tabContents == null || tabContents.holders() != world) {
			tabContents = new CreativeModeTab.ItemDisplayParameters(player.connection.enabledFeatures(), commands && minecraft.options.operatorItemsTab().get(), world);
			emptyTabs.clear();
			// The search tab collects what is in the others, so those go first
			for (CreativeModeTab tab : CreativeModeTabs.allTabs()) if (tab.getType() == CreativeModeTab.Type.CATEGORY) emptyTabs.add(tab);
			for (CreativeModeTab tab : CreativeModeTabs.allTabs()) if (tab.getType() != CreativeModeTab.Type.CATEGORY) emptyTabs.add(tab);
		}
		if (tabPractice == null) {
			CreativeModeTab.ItemDisplayParameters contents = tabContents;
			tabPractice = CompletableFuture.runAsync(() -> practiceTabs(contents), Util.backgroundExecutor());
		}
		if (!tabPractice.isDone()) return;
		long end = System.nanoTime() + 1_000_000;
		try {
			do {
				emptyTabs.element().buildContents(tabContents);
				emptyTabs.remove();
			} while (!emptyTabs.isEmpty() && System.nanoTime() < end);
			if (!emptyTabs.isEmpty()) return;
			// Lets the game do this its own way too, because Fabric adds a step at the end. It only skips the tabs themselves.
			CreativeModeTabs.tryRebuildTabContents(tabContents.enabledFeatures(), tabContents.hasPermissions(), world);
			searchWaits = true;
		} catch (RuntimeException e) {
			// Another mod made a mistake with its items. The game finds it again when the inventory opens, and that is the place for it.
			PneumonoClient.LOGGER.debug("Could not fill the creative inventory ahead of time", e);
		}
		tabsDone = world;
	}

	/**
	 * Java is slow with code that it has not run before. That made a single tab take up to 45 ms, in the first seconds after joining.
	 * So another thread makes all items once and forgets them again. Only the game's own ones, because other mods may not expect that.
	 */
	private static void practiceTabs(CreativeModeTab.ItemDisplayParameters contents) {
		try {
			Set<ItemStack> all = ItemStackLinkedSet.createTypeAndComponentsSet();
			for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
				if (tab.getType() != CreativeModeTab.Type.CATEGORY || !BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab).getNamespace().equals("minecraft")) continue;
				((CreativeModeTabAccess) tab).pneumono$items().accept(contents, (item, where) -> {
					if (!all.contains(item)) all.add(item);
				});
			}
			ItemStackLinkedSet.createTypeAndComponentsSet().addAll(all);
		} catch (RuntimeException | LinkageError e) {
			PneumonoClient.LOGGER.debug("Could not practice the creative inventory", e);
		}
	}

	/** Whether this tab has just been filled with the same, also if the inventory opens before the other tabs are done. */
	public boolean isFull(CreativeModeTab tab, CreativeModeTab.ItemDisplayParameters contents) {
		return contents.equals(tabContents) && contents.holders() != tabsDone && !emptyTabs.contains(tab);
	}

	/** For tests: whether all tabs are filled for this world. */
	public boolean tabsDone(LocalPlayer player) {
		return player.level().registryAccess() == tabsDone;
	}

	/** For tests: starts over with the creative inventory. */
	public void forgetTabs() {
		tabContents = null;
		tabsDone = null;
	}

	/** By now all tabs are filled, if not by us then by the inventory. It would also have made its search index, which is background work. */
	void creativeInventoryOpens(LocalPlayer player) {
		tabsDone = player.level().registryAccess();
		if (!searchWaits) return;
		searchWaits = false;
		List<ItemStack> items = List.copyOf(CreativeModeTabs.searchTab().getDisplayItems());
		SessionSearchTrees search = player.connection.searchTrees();
		search.updateCreativeTooltips(player.level().registryAccess(), items);
		search.updateCreativeTags(items);
	}

	/**
	 * Lithium works out how mobs walk over every kind of block, and needs the server's tags for it. On 26.4.1 it waited for the
	 * first block that changes after joining, which then stopped the game for up to half a second. This lets it do that now, on
	 * another thread. It has a lock for that, so a block that changes meanwhile only waits for the rest. The Lithium for 1.21.11
	 * has no lock and does the work while joining anyway, so it is left alone.
	 */
	void tagsLoaded() {
		if (!on()) return;
		BlockState block = Blocks.STONE.defaultBlockState();
		Method work;
		try {
			String lithium = "net.caffeinemc.mods.lithium.common.";
			Class<?> holder = Class.forName(lithium + "block.BlockStateFlagHolder");
			if (!holder.isInstance(block)) return;
			work = Class.forName(lithium + "initialization.BlockInfoInitializer").getMethod("initializeBlockInfoAndGetFlags", holder);
			// Java sets up a class when it is first used. This one and another need each other for that, so two threads that each
			// begin with a different one wait for each other forever. Here it happens before the other thread starts.
			Class.forName(lithium + "block.BlockStateFlags");
		} catch (ReflectiveOperationException e) {
			PneumonoClient.LOGGER.debug("No Lithium, or one that works differently");
			return;
		}
		Util.backgroundExecutor().execute(() -> {
			try {
				work.invoke(null, block);
			} catch (ReflectiveOperationException e) {
				PneumonoClient.LOGGER.warn("Lithium could not look at the blocks yet", e);
			}
		});
	}

	/** New chunks come with light, up to ten of them in one frame. */
	public void startLight() {
		light.start(System.nanoTime(), Frames.length());
	}

	public boolean lightWaits() {
		return spreads() && !light.allows(System.nanoTime());
	}
}
