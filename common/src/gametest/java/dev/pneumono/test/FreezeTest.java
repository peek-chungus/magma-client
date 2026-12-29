package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.Preload;
import dev.pneumono.client.platform.Game;
import dev.pneumono.client.platform.Pipelines;
import dev.pneumono.client.start.ClassList;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Checks the work that is done ahead of time. */
public final class FreezeTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		classes(context);
		lithium(context);
		context.waitFor(mc -> Pipelines.done(), 1200);
		brokenOutlines(context);
		int stops = Pipelines.stops();
		try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(s -> s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE)).create()) {
			Chunks.waitFor(world);
			hashes(context);
			creativeInventory(context);
			mobs(context, world);
			firstSights(context, world);
			stops = Pipelines.stops() - stops;
			if (stops > 0) throw new AssertionError("the game stopped " + stops + " times to make a pipeline");
			reload(context);
		}
	}

	/** Names change between Minecraft versions, and a class that is not found is skipped without a word. */
	private static void classes(ClientGameTestContext context) {
		context.waitFor(mc -> Preload.loaded() >= 0, 1200);
		List<String> all;
		try {
			all = ClassList.read(Preload.LIST);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		List<String> game = all.stream().filter(name -> name.startsWith("net.minecraft.") || name.startsWith("com.mojang.")).toList();
		List<String> missing = game.stream().filter(name -> Preload.class.getClassLoader().getResource(ClassList.name(name).replace('.', '/') + ".class") == null).toList();
		PneumonoClient.LOGGER.info("{} of {} game classes on the list are missing: {}", missing.size(), game.size(), missing);
		if (game.size() < 2000 || missing.size() > game.size() / 100) throw new AssertionError("the list of classes is out of date, so make it again with tools/PlayClasses.java");
		// tools/PlayClasses.java says why
		if (all.stream().anyMatch(name -> name.startsWith("org.spongepowered.") || name.startsWith("com.llamalad7."))) throw new AssertionError("the list has parts of Mixin");
		if (Preload.loaded() < game.size() * 0.98) throw new AssertionError("only " + Preload.loaded() + " of " + game.size() + " classes could be loaded");
	}

	/** The game switches all resource packs off when an effect is broken, but only once it needs that effect. Here nothing glows yet. */
	private static void brokenOutlines(ClientGameTestContext context) {
		String pack = "pneumono-no-outlines";
		Packs.write(pack, "post_effect/entity_outline.json", """
				{"passes": [{"vertex_shader": "core/screenquad", "fragment_shader": "post/blit", "inputs": [{"sampler_name": "In", "target": "nowhere"}], "output": "main"}]}
				""");
		Packs.use(context, pack);
		context.waitFor(mc -> Pipelines.done(), 1200);
		boolean used = context.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds().contains("file/" + pack));
		Packs.use(context, null);
		context.waitFor(mc -> Pipelines.done(), 1200);
		if (!used) throw new AssertionError("loading the glowing outlines ahead of time switched a resource pack off");
	}

	/** The table that Lithium fills when a server has sent its tags. No world is open here, so nothing else can fill it. */
	private static void lithium(ClientGameTestContext context) {
		Object block = Blocks.STONE.defaultBlockState();
		Method known;
		try {
			known = block.getClass().getMethod("lithium$getAllFlagsOrNull");
			Class.forName("net.caffeinemc.mods.lithium.common.initialization.BlockInfoInitializer").getMethod("resetBlockInfo", boolean.class).invoke(null, true);
			if (known.invoke(block) != null) throw new AssertionError("Lithium's table is not empty after a reset");
		} catch (NoSuchMethodException | ClassNotFoundException e) {
			return;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
		context.runOnClient(mc -> CommonLifecycleEvents.TAGS_LOADED.invoker().onTagsLoaded(RegistryAccess.EMPTY, true));
		context.waitFor(mc -> {
			try {
				return known.invoke(block) != null;
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		}, 200);
	}

	/**
	 * On 1.21.11 our mobs on the client learn nothing. Their memory still has to hold the same things as on the server, or the game
	 * crashes when it looks something up. The game itself does it this way on 26.4.1.
	 */
	private static void mobs(ClientGameTestContext context, TestSingleplayerContext world) {
		if (!FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("1.21.11")) return;
		Map<String, Object> server = world.getServer().computeOnServer(s -> brains(s.overworld(), "memories"));
		Map<String, Object> client = context.computeOnClient(mc -> brains(mc.level, "memories"));
		if (client.size() < 80 || !client.equals(server)) throw new AssertionError("mobs remember other things on the client: " + client + " than on the server: " + server);
		Object learned = context.computeOnClient(mc -> brains(mc.level, "availableBehaviorsByPriority").get("entity.minecraft.villager"));
		if (!learned.equals(Set.of())) throw new AssertionError("a villager on the client learned what to do at " + learned);
	}

	/** One of the lists in the brain of each kind of mob. */
	private static Map<String, Object> brains(Level level, String list) {
		Map<String, Object> all = new TreeMap<>();
		try {
			Field field = Brain.class.getDeclaredField(list);
			field.setAccessible(true);
			for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
				if (type.create(level, EntitySpawnReason.LOAD) instanceof LivingEntity mob) all.put(type.getDescriptionId(), new HashSet<>(((Map<?, ?>) field.get(mob.getBrain())).keySet()));
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
		return all;
	}

	/** Each of these made the game stop to make a pipeline, with one mod or another. */
	private static void firstSights(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runCommand("execute at @a run fill ^-3 ^-1 ^3 ^3 ^-1 ^8 water");
		world.getServer().runCommand("execute at @a run summon oak_boat ^ ^ ^5");
		world.getServer().runCommand("execute at @a run summon villager ^2 ^ ^5 {NoAI:1b,Silent:1b,Glowing:1b}");
		context.waitTicks(20);
		context.takeScreenshot("freeze-first-sights");
		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(5);
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	/** As when a server sends its own resources while you play. */
	private static void reload(ClientGameTestContext context) {
		context.runOnClient(Minecraft::reloadResourcePacks);
		context.waitTick();
		context.waitFor(mc -> !Game.loading() && Pipelines.done(), 1200);
		context.waitTicks(20);
		context.takeScreenshot("freeze-after-reload");
		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(5);
		context.takeScreenshot("freeze-menu-after-reload");
		context.setScreen(() -> null);
	}

	/** Sets of items need this number, and "Fewer freezes" remembers a part of it. It has to stay the one that the game computes. */
	private static void hashes(ClientGameTestContext context) {
		Modules.FEWER_FREEZES.enabled.set(false);
		List<Integer> normal = context.computeOnClient(mc -> hashes());
		Modules.FEWER_FREEZES.enabled.reset();
		if (!context.computeOnClient(mc -> hashes()).equals(normal)) throw new AssertionError("items have another hash with \"Fewer freezes\"");
	}

	private static List<Integer> hashes() {
		List<Integer> all = new ArrayList<>();
		for (Item item : BuiltInRegistries.ITEM) {
			ItemStack stack = new ItemStack(item);
			all.add(ItemStack.hashItemAndComponents(stack));
			stack.set(DataComponents.CUSTOM_NAME, Component.literal("not like the others"));
			all.add(ItemStack.hashItemAndComponents(stack));
		}
		return all;
	}

	private static void creativeInventory(ClientGameTestContext context) {
		context.waitFor(mc -> Modules.FEWER_FREEZES.tabsDone(mc.player), 1200);
		boolean ready = context.computeOnClient(mc -> !CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), operatorTab(mc), mc.player.level().registryAccess()));
		if (!ready) throw new AssertionError("the creative inventory was not filled after the world had loaded");
		int empty = context.computeOnClient(mc -> (int) CreativeModeTabs.allTabs().stream().filter(tab -> tab.getType() == CreativeModeTab.Type.CATEGORY && tab.getDisplayItems().isEmpty()).count());
		// The one for operators is empty unless it is switched on
		if (empty > 1) throw new AssertionError(empty + " tabs of the creative inventory are empty");
		context.runOnClient(mc -> Game.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), operatorTab(mc))));
		context.waitTicks(2);
		int found = context.computeOnClient(mc -> mc.player.connection.searchTrees().creativeNameSearch().search("diamond sword").size());
		if (found == 0) throw new AssertionError("the search in the creative inventory finds nothing");
		context.takeScreenshot("freeze-creative-inventory");
		context.setScreen(() -> null);
		Modules.FEWER_FREEZES.enabled.set(false);
		List<String> normal = itemsAfter(context, 0);
		Modules.FEWER_FREEZES.enabled.reset();
		// The inventory can also open when only a few of the tabs are done
		for (int ticks : new int[] {0, 1, 3, 40}) {
			List<String> ours = itemsAfter(context, ticks);
			if (!ours.equals(normal)) throw new AssertionError("the creative inventory has other items when it opens after " + ticks + " ticks: " + ours + " and not " + normal);
		}
	}

	/** What is in the creative inventory if it opens this long after joining a new world. */
	private static List<String> itemsAfter(ClientGameTestContext context, int ticks) {
		context.runOnClient(mc -> {
			Modules.FEWER_FREEZES.forgetTabs();
			for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
				tab.getDisplayItems().clear();
				tab.getSearchTabDisplayItems().clear();
			}
			try {
				Field last = CreativeModeTabs.class.getDeclaredField("CACHED_PARAMETERS");
				last.setAccessible(true);
				last.set(null, null);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		context.waitTicks(ticks);
		return context.computeOnClient(FreezeTest::items);
	}

	private static List<String> items(Minecraft minecraft) {
		CreativeModeTabs.tryRebuildTabContents(minecraft.player.connection.enabledFeatures(), operatorTab(minecraft), minecraft.player.level().registryAccess());
		return CreativeModeTabs.allTabs().stream().map(tab -> tab.getDisplayItems().stream().map(FreezeTest::describe).toList() + " / " + tab.getSearchTabDisplayItems().stream().map(FreezeTest::describe).toList()).toList();
	}

	private static String describe(ItemStack stack) {
		return stack.getItem() + " " + stack.getComponentsPatch();
	}

	private static boolean operatorTab(Minecraft minecraft) {
		return minecraft.options.operatorItemsTab().get();
	}
}
