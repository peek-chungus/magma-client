package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.early.EarlyServer;
import dev.pneumono.client.early.EarlyWorld;
import dev.pneumono.client.platform.Game;
import dev.pneumono.test.server.CreateWorldScreenAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.impl.client.gametest.context.TestSingleplayerContextImpl;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.fabricmc.fabric.impl.client.gametest.world.TestWorldSaveImpl;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Small things that have to be as usual when the player presses Create and the early world becomes the real one, or does something else instead. */
public final class EarlyTakeOverTest implements FabricClientGameTest {
	private static final String PACK = "left-off";
	/** In ticks. Making a world takes a while on a slow computer. */
	private static final int TIMEOUT = 1200;

	private final List<String> problems = new ArrayList<>();
	private EarlyServer early;
	/** The folder in which a crash would be reported while the game waits for the world. */
	private Path crashFolder;
	private boolean joined;
	private volatile boolean closing;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		ScreenEvents.BEFORE_INIT.register((minecraft, screen, width, height) -> {
			if (early != null && crashFolder == null && screen instanceof LevelLoadingScreen) crashFolder = early.getServerDirectory();
		});
		ServerPlayConnectionEvents.JOIN.register((connection, sender, server) -> {
			if (server != early || joined) return;
			joined = true;
			chestIsSafe(server);
		});
		MinecraftServer[] stopped = new MinecraftServer[1];
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> stopped[0] = server);
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			if (!closing) return;
			MinecraftServer making = EarlyWorlds.server();
			ClientLifecycleEvents.CLIENT_STOPPING.invoker().onClientStopping(minecraft);
			// The game ends its other threads next, and a server that still needs one of them would keep the game from ever ending.
			check(stopped[0] == making, "the game closes while a server is still running");
			closing = false;
		});
		Modules.FAST_WORLD_LOAD.enabled.set(true);
		EarlyWorlds.allow(true);
		try {
			context.waitFor(minecraft -> !ThreadingImpl.isServerRunning);
			context.runOnClient(minecraft -> CreateWorldScreen.openFresh(minecraft, () -> Game.setScreen(new TitleScreen())));
			context.runOnClient(minecraft -> {
				addPack();
				settings().setAllowCommands(true);
				settings().setBonusChest(true);
				settings().setWorldType(new WorldCreationUiState.WorldTypeEntry(settings().getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)));
			});
			context.waitFor(minecraft -> EarlyWorlds.chunksReady() > 0, TIMEOUT);
			early = context.computeOnClient(minecraft -> EarlyWorlds.server());
			Path folder = context.computeOnClient(minecraft -> minecraft.getLevelSource().getBaseDir().resolve(settings().getTargetFolder()));
			context.clickScreenButton("selectWorld.create");
			try (TestSingleplayerContext world = playing(context, folder)) {
				check(context.computeOnClient(minecraft -> minecraft.getSingleplayerServer() == early), "the world was not made early, so this tested nothing");
				check(context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath()).equals(crashFolder), "the report of a crash while the game waits for the world goes to a folder that gets deleted: " + crashFolder);
				check(joined, "the test missed the moment when the player joined");
				switchOnPack(context, world);
			}
			optimize(context);
			context.runOnClient(minecraft -> CreateWorldScreen.openFresh(minecraft, () -> Game.setScreen(new TitleScreen())));
			context.waitFor(minecraft -> EarlyWorlds.server() != null, TIMEOUT);
			closing = true;
			context.waitFor(minecraft -> !closing);
			context.setScreen(TitleScreen::new);
		} finally {
			early = null;
			EarlyWorlds.allow(false);
			Modules.FAST_WORLD_LOAD.enabled.reset();
		}
		if (!problems.isEmpty()) throw new AssertionError(String.join("\n", problems));
	}

	/** This uses up the data that was loaded on the list of worlds. Back there, whatever the player opens next needs some too. */
	private static void optimize(ClientGameTestContext context) {
		EarlyWorlds.left(context);
		context.setScreen(() -> new SelectWorldScreen(new TitleScreen()));
		context.waitFor(minecraft -> readyOnTheList(), TIMEOUT);
		context.runOnClient(minecraft -> list().setSelected(list().children().stream().filter(WorldSelectionList.WorldListEntry.class::isInstance).findFirst().orElseThrow()));
		context.clickScreenButton("selectWorld.edit");
		context.clickScreenButton("selectWorld.edit.optimize");
		context.clickScreenButton("selectWorld.backupJoinSkipButton");
		context.waitFor(minecraft -> !(Game.screen() instanceof BackupConfirmScreen), TIMEOUT);
		context.waitFor(minecraft -> readyOnTheList(), TIMEOUT);
	}

	private static boolean readyOnTheList() {
		return Game.screen() instanceof SelectWorldScreen && EarlyWorld.screenIsReady();
	}

	private static WorldSelectionList list() {
		return (WorldSelectionList) Game.screen().children().stream().filter(WorldSelectionList.class::isInstance).findFirst().orElseThrow();
	}

	/** The game places the bonus chest only once. If it dies now, a world that counts as made without that chest being saved will never have one. */
	private void chestIsSafe(MinecraftServer server) {
		try {
			CompoundTag world = NbtIo.readCompressed(server.getWorldPath(LevelResource.LEVEL_DATA_FILE), NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("Data");
			Path chunks = DimensionType.getStorageFolder(Level.OVERWORLD, server.getWorldPath(LevelResource.ROOT)).resolve("region");
			check(!world.getBooleanOr("initialized", false) || Files.isDirectory(chunks), "the saved world counts as made, but its bonus chest was not saved");
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** The player added a data pack on the Create World screen, but left it off. */
	private void switchOnPack(ClientGameTestContext context, TestSingleplayerContext world) {
		boolean known = world.getServer().computeOnServer(server -> {
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "datapack enable \"file/" + PACK + "\"");
			return server.getPackRepository().isAvailable("file/" + PACK);
		});
		check(known, "the game does not know the data pack that is in the world's folder");
		if (known) context.waitFor(minecraft -> minecraft.getSingleplayerServer().getPackRepository().getSelectedIds().contains("file/" + PACK), TIMEOUT);
	}

	/** What the screen with the data packs does when a pack is dropped on it and the player presses Done. */
	private static void addPack() {
		var screen = (CreateWorldScreenAccess) Game.screen();
		var packs = screen.pneumono$packs(settings().getSettings().dataConfiguration());
		int format = SharedConstants.getCurrentVersion().packVersion(PackType.SERVER_DATA).major();
		try {
			Path pack = Files.createDirectory(packs.getFirst().resolve(PACK));
			Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"left off\",\"min_format\":" + format + ",\"max_format\":" + format + "}}");
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		packs.getSecond().reload();
		screen.pneumono$usePacks(packs.getSecond(), true, config -> {});
	}

	private static WorldCreationUiState settings() {
		return ((CreateWorldScreen) Game.screen()).getUiState();
	}

	private static TestSingleplayerContext playing(ClientGameTestContext context, Path folder) {
		context.waitFor(minecraft -> minecraft.level != null && !(Game.screen() instanceof LevelLoadingScreen), TIMEOUT);
		TestSingleplayerContext world = new TestSingleplayerContextImpl(context, new TestWorldSaveImpl(context, folder), context.computeOnClient(Minecraft::getSingleplayerServer));
		Chunks.waitFor(world);
		return world;
	}

	private void check(boolean ok, String problem) {
		if (!ok) problems.add(problem);
	}
}
