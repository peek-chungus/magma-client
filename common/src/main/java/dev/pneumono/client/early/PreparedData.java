package dev.pneumono.client.early;

import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.mixin.CreateWorldScreenAccess;
import dev.pneumono.client.platform.GameData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.util.Util;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The game data that a world needs (biomes, recipes, loot tables and so on), loaded while the player is still looking at their
 * list of worlds. The game only starts loading it after the click, and stands still until it is there. It goes to one Create
 * World screen or one saved world, because what a world changes in it must not reach the next one.
 */
public final class PreparedData {
	private record Loaded(CloseableResourceManager resources, ReloadableServerResources managers, LayeredRegistryAccess<RegistryLayer> registries,
			WorldLoader.DataLoadContext context) {
		/** What the game does at the end of loading. Only a saved world brings dimensions of its own. */
		<D, R> R finish(WorldDataConfiguration packs, WorldLoader.WorldDataSupplier<D> details, WorldLoader.ResultFactory<D, R> result) {
			WorldLoader.DataLoadOutput<D> output = details.get(GameData.context(context, packs));
			GameData.makeCurrent(managers);
			return result.create(resources, managers, registries.replaceFrom(RegistryLayer.DIMENSIONS, output.finalDimensions()), output.cookie());
		}

		WorldCreationUiState newWorld() {
			WorldGenSettings world = new WorldGenSettings(WorldOptions.defaultWithRandomSeed(), GameData.normalDimensions(context));
			WorldCreationUiState ui = new WorldCreationUiState(Minecraft.getInstance().getLevelSource().getBaseDir(), new WorldCreationContext(world, registries, managers, context.dataConfiguration()),
					Optional.of(WorldPresets.NORMAL), OptionalLong.empty());
			// The screen does this when it opens. Before that, structures are off.
			ui.onChanged();
			return ui;
		}
	}

	/** Set while the game is only asked what it would load. */
	private static boolean asking;
	private static WorldLoader.InitConfig answer;

	private final CompletableFuture<WorldDataConfiguration> packs;
	private final CompletableFuture<Loaded> loading;
	private volatile boolean unwanted;

	/** Loads the data and tells the render thread when it is there. */
	private PreparedData(WorldLoader.InitConfig config, Consumer<PreparedData> ready) {
		Executor background = whileWanted(Util.backgroundExecutor());
		Executor renderThread = whileWanted(Minecraft.getInstance());
		long start = System.nanoTime();
		packs = CompletableFuture.supplyAsync(() -> choosePacks(config), background);
		// 1.21.11 does the first half before this returns, so it has to be called in the background as well.
		loading = packs.thenComposeAsync(packs -> WorldLoader.load(config, context -> new WorldLoader.DataLoadOutput<>(context, context.datapackDimensions()),
				Loaded::new, background, renderThread), background);
		loading.thenAcceptAsync(loaded -> {
			PneumonoClient.LOGGER.info("Early world: data for the list of worlds ready after {} ms", (System.nanoTime() - start) / 1_000_000);
			ready.accept(this);
		}, renderThread);
	}

	/** Loads what a new world needs. Returns null if the game does not say what that is, because another mod changed it. */
	static PreparedData load(Consumer<PreparedData> ready) {
		asking = true;
		try {
			CreateWorldScreenAccess.pneumono$open(Minecraft.getInstance(), () -> {}, null, null, WorldPresets.NORMAL, null);
		} catch (RuntimeException e) {
			PneumonoClient.LOGGER.warn("Could not find out what the Create World screen loads", e);
		} finally {
			asking = false;
		}
		WorldLoader.InitConfig config = answer;
		answer = null;
		return config == null ? null : new PreparedData(config, ready);
	}

	public static boolean asking() {
		return asking;
	}

	/** The Create World screen is about to load this. Returns whether that was only a question. */
	public static boolean answered(WorldLoader.InitConfig config) {
		if (asking) answer = config;
		return asking;
	}

	/** Finds all data packs there are and picks those that this world uses. */
	private static WorldDataConfiguration choosePacks(WorldLoader.InitConfig config) {
		WorldLoader.PackConfig packs = config.packConfig();
		return MinecraftServer.configurePackRepository(packs.packRepository(), packs.initialDataConfig(), packs.initMode(), packs.safeMode());
	}

	private Executor whileWanted(Executor executor) {
		return task -> executor.execute(() -> {
			if (!unwanted) task.run();
		});
	}

	boolean ready() {
		return loading.isDone() && !loading.isCompletedExceptionally();
	}

	/** What a Create World screen starts with if it gets this data. */
	WorldCreationUiState newWorld() {
		return loading.join().newWorld();
	}

	void throwAway() {
		unwanted = true;
		loading.thenAccept(loaded -> loaded.resources.close());
	}

	/**
	 * Does the rest of the loading with this data, as if it had just been loaded. Without data, if the world uses other data
	 * packs, or if anything went wrong, everything is loaded as usual.
	 */
	public static <D, R> CompletableFuture<R> finish(PreparedData data, WorldLoader.InitConfig config, WorldLoader.WorldDataSupplier<D> details, WorldLoader.ResultFactory<D, R> result,
			Executor renderThread, Supplier<CompletableFuture<R>> load) {
		return data == null ? load.get() : data.finish(config, details, result, renderThread, load);
	}

	private <D, R> CompletableFuture<R> finish(WorldLoader.InitConfig config, WorldLoader.WorldDataSupplier<D> details, WorldLoader.ResultFactory<D, R> result,
			Executor renderThread, Supplier<CompletableFuture<R>> load) {
		// The world goes on with this list of packs, so it has to be chosen in any case.
		WorldDataConfiguration wanted = choosePacks(config);
		return packs.thenCompose(packs -> {
			boolean same = packs.dataPacks().getEnabled().equals(wanted.dataPacks().getEnabled()) && packs.enabledFeatures().equals(wanted.enabledFeatures());
			return same ? loading.thenApplyAsync(loaded -> loaded.finish(wanted, details, result), renderThread) : CompletableFuture.completedFuture(null);
		}).exceptionally(error -> {
			PneumonoClient.LOGGER.warn("Could not use the data that was loaded early", error);
			return null;
		}).thenCompose(done -> {
			if (done != null) return CompletableFuture.completedFuture(done);
			throwAway();
			return load.get();
		});
	}
}
