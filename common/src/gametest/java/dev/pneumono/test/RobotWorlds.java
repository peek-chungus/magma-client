package dev.pneumono.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.platform.Game;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.impl.client.gametest.context.TestSingleplayerContextImpl;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.fabricmc.fabric.impl.client.gametest.world.TestWorldSaveImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.apache.commons.io.FileUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Worlds with random settings, for {@link RobotTest}. Hesitates on the Create World screen and changes its mind like a
 * player, presses Create at any moment, and checks that the world is what the screen said, also after it was saved and
 * opened again.
 */
final class RobotWorlds {
	/** In ticks. Making a world takes a while on a slow computer. */
	private static final int TIMEOUT = 3000;
	private static final String[] NAMES = {"", " ", "New World", "a/b:c*", "con", "\u6f22\u5b57", "..", "name.", "x"};
	private static final String[] SEEDS = {"", "0", "42", "-7", " 8675309 ", "glacier", "\u6f22\u5b57"};
	/** Runs in the next client tick. */
	private static volatile Runnable inTick;
	private static boolean listening;

	private final ClientGameTestContext context;
	private final Random random;
	private final Consumer<String> say;

	RobotWorlds(ClientGameTestContext context, Random random, Consumer<String> say) {
		this.context = context;
		this.random = random;
		this.say = say;
		if (listening) return;
		listening = true;
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			Runnable action = inTick;
			if (action == null) return;
			action.run();
			inTick = null;
		});
	}

	void make() {
		List<Path> before = saves();
		boolean early = random.nextInt(4) > 0;
		say.accept(early ? "make worlds early" : "make worlds like the game does");
		EarlyWorlds.allow(early);
		try {
			open();
			Path folder = create();
			if (random.nextInt(3) == 0) {
				say.accept("make the same world again");
				recreate();
				delete(create());
			}
			delete(folder);
			check(saves().equals(before), "worlds were left behind: " + saves());
			context.waitFor(mc -> !ThreadingImpl.isServerRunning && EarlyWorldTest.nothingLeft(mc), TIMEOUT);
		} finally {
			EarlyWorlds.allow(false);
		}
	}

	/** Changes a few settings, makes the world, plays for a moment and leaves. Returns the world's folder. */
	private Path create() {
		for (int i = random.nextInt(8); i > 0; i--) change();
		wait(random.nextInt(3) == 0 ? 0 : random.nextInt(120));
		Map<String, String> wanted = context.computeOnClient(mc -> said(ui()));
		Path folder = context.computeOnClient(mc -> mc.getLevelSource().getBaseDir().resolve(ui().getTargetFolder()));
		List<Path> before = saves();
		check(!before.contains(folder), folder + " is already there");
		say.accept("create in " + folder.getFileName() + " " + wanted.entrySet().stream().filter(e -> !e.getKey().startsWith("rule ")).toList());
		press(b -> isCalled(b, "selectWorld.create"));
		context.waitFor(mc -> {
			// The game asks again for worlds with experimental settings.
			if (Game.screen() instanceof ConfirmScreen && inTick == null) inTick = () -> click(b -> true);
			return mc.level != null && !(Game.screen() instanceof LevelLoadingScreen);
		}, TIMEOUT);
		MinecraftServer running = context.computeOnClient(Minecraft::getSingleplayerServer);
		check(!before.contains(folder) && saves().contains(folder) && saves().size() == before.size() + 1, "the world is not in " + folder + " but in " + saves());
		BlockPos[] marker = new BlockPos[1];
		TestSingleplayerContext world = new TestSingleplayerContextImpl(context, new TestWorldSaveImpl(context, folder), running);
		try (world) {
			same(wanted, world, "the new world");
			if (random.nextInt(4) > 0) Chunks.waitFor(world);
			wait(random.nextInt(40));
			marker[0] = world.getServer().computeOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				BlockPos at = player.blockPosition().above(3);
				server.overworld().setBlockAndUpdate(at, Blocks.DIAMOND_BLOCK.defaultBlockState());
				player.getInventory().add(new ItemStack(Items.DIAMOND, 7));
				return at;
			});
			wait(random.nextInt(10));
		}
		noServer();
		if (random.nextInt(3) == 0) return folder;
		say.accept("open it again");
		try (TestSingleplayerContext again = world.getWorldSave().open()) {
			same(wanted, again, "the saved world");
			again.getServer().runOnServer(server -> {
				check(server.overworld().getBlockState(marker[0]).is(Blocks.DIAMOND_BLOCK), "a block was not saved");
				check(server.getPlayerList().getPlayers().getFirst().getInventory().countItem(Items.DIAMOND) == 7, "the player's items were not saved");
			});
		}
		noServer();
		return folder;
	}

	private void open() {
		say.accept("open Create World");
		context.runOnClient(mc -> CreateWorldScreen.openFresh(mc, () -> Game.setScreen(new TitleScreen())));
		context.waitForScreen(CreateWorldScreen.class);
	}

	/** The button for it in the list of worlds. */
	private void recreate() {
		context.setScreen(() -> new SelectWorldScreen(new TitleScreen()));
		context.waitFor(mc -> {
			for (var child : Game.screen().children()) {
				if (!(child instanceof WorldSelectionList list)) continue;
				for (var entry : list.children()) {
					if (!(entry instanceof WorldSelectionList.WorldListEntry)) continue;
					list.setSelected(entry);
					return true;
				}
			}
			return false;
		}, TIMEOUT);
		press(b -> isCalled(b, "selectWorld.recreate"));
		context.waitFor(mc -> Game.screen() instanceof CreateWorldScreen, TIMEOUT);
	}

	private void change() {
		int what = random.nextInt(13);
		switch (what) {
			case 0 -> set("name", () -> ui().setName(any(NAMES)));
			case 1, 2 -> set("seed", () -> ui().setSeed(any(SEEDS)));
			case 3 -> set("mode", () -> ui().setGameMode(any(WorldCreationUiState.SelectedGameMode.values())));
			case 4 -> set("difficulty", () -> ui().setDifficulty(any(Difficulty.values())));
			case 5 -> set("commands", () -> ui().setAllowCommands(random.nextBoolean()));
			case 6 -> set("bonus chest", () -> ui().setBonusChest(random.nextBoolean()));
			case 7 -> set("structures", () -> ui().setGenerateStructures(random.nextBoolean()));
			case 8 -> set("world type", () -> ui().setWorldType(ui().getNormalPresetList().get(random.nextInt(ui().getNormalPresetList().size()))));
			case 9 -> set("game rule", this::gameRule);
			case 10 -> {
				int[] size = {random.nextInt(320, 1281), random.nextInt(240, 721)};
				say.accept("window " + size[0] + "x" + size[1]);
				context.getInput().resizeWindow(size[0], size[1]);
				context.waitTick();
			}
			case 11 -> {
				say.accept("leave and come back");
				press(b -> isCalled(b, "gui.cancel"));
				wait(random.nextInt(20));
				open();
			}
			default -> experiment();
		}
		if (random.nextBoolean()) wait(random.nextInt(60));
	}

	private void set(String what, Runnable change) {
		context.runOnClient(mc -> change.run());
		say.accept("choose " + what);
	}

	private void gameRule() {
		GameRules rules = ui().getGameRules().copy(ui().getSettings().dataConfiguration().enabledFeatures());
		List<GameRule<?>> switches = rules.availableRules().filter(rule -> rules.get(rule) instanceof Boolean).toList();
		@SuppressWarnings("unchecked") GameRule<Boolean> rule = (GameRule<Boolean>) switches.get(random.nextInt(switches.size()));
		rules.set(rule, !rules.get(rule), null);
		ui().setGameRules(rules);
	}

	/** Switches one of the game's experiments, which loads all data packs again. */
	private void experiment() {
		say.accept("an experiment");
		context.runOnClient(mc -> {
			for (var child : List.copyOf(Game.screen().children())) if (child instanceof TabNavigationBar tabs) tabs.selectTab(2, false);
		});
		press(b -> isCalled(b, "selectWorld.experiments"));
		int which = random.nextInt(3);
		context.waitTick();
		press(b -> b instanceof CycleButton<?> && buttons(Game.screen()).stream().filter(CycleButton.class::isInstance).toList().indexOf(b) == which);
		press(b -> isCalled(b, "gui.done"));
		context.waitFor(mc -> {
			if (Game.screen() instanceof ConfirmScreen && inTick == null) inTick = () -> click(b -> true);
			return Game.screen() instanceof CreateWorldScreen;
		}, TIMEOUT);
	}

	/** What the Create World screen says. */
	private static Map<String, String> said(WorldCreationUiState ui) {
		Map<String, String> said = new TreeMap<>();
		said.put("name", ui.getName().trim());
		said.put("mode", ui.getGameMode().gameType.getName());
		said.put("hardcore", "" + ui.isHardcore());
		said.put("difficulty", ui.getDifficulty().getSerializedName());
		said.put("commands", "" + ui.isAllowCommands());
		said.put("seed", "" + ui.getSettings().options().seed());
		said.put("structures", "" + ui.getSettings().options().generateStructures());
		said.put("generator", generator(ui.getSettings().selectedDimensions().overworld()));
		said.put("packs", "" + ui.getSettings().dataConfiguration().dataPacks().getEnabled());
		rules(said, ui.getGameRules());
		return said;
	}

	private static Map<String, String> is(MinecraftServer server) {
		ServerLevel level = server.overworld();
		Map<String, String> is = new TreeMap<>();
		is.put("name", server.getWorldData().getLevelName());
		is.put("mode", server.getPlayerList().getPlayers().getFirst().gameMode.getGameModeForPlayer().getName());
		is.put("hardcore", "" + server.getWorldData().isHardcore());
		is.put("difficulty", server.getWorldData().getDifficulty().getSerializedName());
		is.put("commands", "" + server.getWorldData().isAllowCommands());
		is.put("seed", "" + level.getSeed());
		is.put("structures", "" + level.structureManager().shouldGenerateStructures());
		is.put("generator", generator(level.getChunkSource().getGenerator()));
		is.put("packs", "" + server.getWorldData().getDataConfiguration().dataPacks().getEnabled());
		rules(is, level.getGameRules());
		return is;
	}

	private static void rules(Map<String, String> to, GameRules rules) {
		rules.availableRules().forEach(rule -> to.put("rule " + rule.id(), rules.getAsString(rule)));
	}

	private static String generator(ChunkGenerator generator) {
		return generator.getClass().getSimpleName() + " " + generator.getBiomeSource().getClass().getSimpleName()
				+ (generator instanceof NoiseBasedChunkGenerator noise ? " " + noise.generatorSettings().unwrapKey().orElse(null) : "");
	}

	private void same(Map<String, String> wanted, TestSingleplayerContext world, String what) {
		Map<String, String> is = world.getServer().computeOnServer(RobotWorlds::is);
		List<String> other = wanted.keySet().stream().filter(key -> !wanted.get(key).equals(is.get(key))).map(key -> key + " is " + is.get(key) + " instead of " + wanted.get(key)).toList();
		// An experiment can add a game rule that the screen does not know yet.
		check(other.isEmpty(), what + " is not what the screen said: " + other);
		double fromSpawn = world.getServer().computeOnServer(server -> {
			BlockPos at = server.getPlayerList().getPlayers().getFirst().blockPosition(), spawn = server.getWorldData().overworldData().getRespawnData().pos();
			return Math.hypot(at.getX() - spawn.getX(), at.getZ() - spawn.getZ());
		});
		check(fromSpawn < 40, "the player is " + fromSpawn + " blocks away from the spawn point of " + what);
		check(context.computeOnClient(mc -> mc.gameMode.getPlayerMode().getName()).equals(wanted.get("mode")), "the player has another game mode in " + what);
		check(servers() == 1, servers() + " servers run in " + what);
	}

	private static long servers() {
		return Thread.getAllStackTraces().keySet().stream().filter(thread -> thread.getName().equals("Server thread")).count();
	}

	private void noServer() {
		context.waitFor(mc -> !ThreadingImpl.isServerRunning && servers() == 0, 400);
	}

	// Helpers

	private static WorldCreationUiState ui() {
		return ((CreateWorldScreen) Game.screen()).getUiState();
	}

	private <T> T any(T[] of) {
		return of[random.nextInt(of.length)];
	}

	private void wait(int ticks) {
		context.waitTicks(ticks);
	}

	/** Clicks a button inside a tick, like a player does. In the test API's own tasks, the game can't wait for its server. */
	private void press(Predicate<AbstractButton> which) {
		AssertionError[] missing = new AssertionError[1];
		inTick = () -> {
			try {
				click(which);
			} catch (AssertionError e) {
				// Thrown here, it would crash the game.
				missing[0] = e;
			}
		};
		context.waitFor(mc -> inTick == null, TIMEOUT);
		if (missing[0] != null) throw missing[0];
	}

	private static void click(Predicate<AbstractButton> which) {
		Screen screen = Game.screen();
		AbstractButton button = buttons(screen).stream().filter(which).findFirst().orElseThrow(() -> new AssertionError("no such button on " + screen));
		screen.mouseClicked(new MouseButtonEvent(button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
	}

	private static List<AbstractButton> buttons(ContainerEventHandler in) {
		List<AbstractButton> found = new ArrayList<>();
		for (var child : in.children()) {
			if (child instanceof AbstractButton button) found.add(button);
			if (child instanceof ContainerEventHandler more) found.addAll(buttons(more));
		}
		return found;
	}

	private static boolean isCalled(AbstractButton button, String key) {
		return button.getMessage().getContents() instanceof TranslatableContents text && text.getKey().equals(key);
	}

	private List<Path> saves() {
		Path folder = context.computeOnClient(mc -> mc.getLevelSource().getBaseDir());
		if (!Files.isDirectory(folder)) return List.of();
		try (var files = Files.list(folder)) {
			return files.sorted().toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void delete(Path world) {
		try {
			FileUtils.deleteDirectory(world.toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
