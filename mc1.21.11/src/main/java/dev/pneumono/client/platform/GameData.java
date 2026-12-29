package dev.pneumono.client.platform;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import dev.pneumono.client.early.PreparedData;
import dev.pneumono.client.mixin.PrimaryLevelDataAccess;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.storage.WorldData;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * The registries, recipes and so on that one world runs on. The game loads them anew for every world it opens, and so does
 * this. Two servers must never share them, because mods change them while a server starts.
 */
public final class GameData {
	/** What a world is made of: the data packs in use, and the dimensions picked on the Create World screen. */
	public record Source(List<String> enabled, List<String> disabled, FeatureFlagSet features, JsonElement dimensions) {
		public static Source of(WorldCreationContext screen) {
			WorldDataConfiguration packs = screen.dataConfiguration();
			return new Source(List.copyOf(packs.dataPacks().getEnabled()), List.copyOf(packs.dataPacks().getDisabled()), packs.enabledFeatures(), write(screen.selectedDimensions(), screen.worldgenLoadContext()));
		}

		private WorldDataConfiguration packs() {
			return new WorldDataConfiguration(new DataPackConfig(enabled, disabled), features);
		}

		/** Dimensions point into the registries they came from. Like the game does after a data pack change, this writes them down to be read back with others. */
		private static JsonElement write(WorldDimensions dimensions, HolderLookup.Provider registries) {
			return WorldDimensions.CODEC.codec().encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), dimensions).getOrThrow();
		}
	}

	private record Dimensions(Source source, WorldDimensions picked, WorldDimensions.Complete complete) {}

	private final CloseableResourceManager resources;
	private final ReloadableServerResources managers;
	private final LayeredRegistryAccess<RegistryLayer> registries;
	private final Dimensions dimensions;

	private GameData(CloseableResourceManager resources, ReloadableServerResources managers, LayeredRegistryAccess<RegistryLayer> registries, Dimensions dimensions) {
		this.resources = resources;
		this.managers = managers;
		this.registries = registries;
		this.dimensions = dimensions;
	}

	/** Loads the data packs and dimensions picked on the Create World screen, unless they were loaded before. The render thread calls {@code ready} once the data is in use. This version does most of it before it returns. */
	public static CompletableFuture<GameData> load(Source source, PackRepository packs, PreparedData prepared, Executor background, Executor renderThread, Consumer<GameData> ready) {
		WorldLoader.InitConfig config = new WorldLoader.InitConfig(new WorldLoader.PackConfig(packs, source.packs(), false, false),
				Commands.CommandSelection.INTEGRATED, LevelBasedPermissionSet.GAMEMASTER);
		WorldLoader.WorldDataSupplier<Dimensions> details = context -> {
			WorldDimensions picked = WorldDimensions.CODEC.codec().parse(context.datapackWorldgen().createSerializationContext(JsonOps.INSTANCE), source.dimensions).getOrThrow();
			WorldDimensions.Complete complete = picked.bake(context.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM));
			return new WorldLoader.DataLoadOutput<>(new Dimensions(source, picked, complete), complete.dimensionsRegistryAccess());
		};
		WorldLoader.ResultFactory<Dimensions, GameData> result = (resources, managers, registries, dimensions) -> {
			GameData data = new GameData(resources, managers, registries, dimensions);
			ready.accept(data);
			return data;
		};
		return PreparedData.finish(prepared, config, details, result, renderThread, () -> WorldLoader.load(config, details, result, background, renderThread));
	}

	/** Everything a server needs to make a world. */
	public WorldStem stem(LevelSettings settings, WorldOptions options) {
		Lifecycle lifecycle = registries.compositeAccess().allRegistriesLifecycle()
				.add(FeatureFlags.isExperimental(dimensions.source.features) ? Lifecycle.experimental() : Lifecycle.stable());
		return new WorldStem(resources, managers, registries, new PrimaryLevelData(settings, options, dimensions.complete.specialWorldProperty(), lifecycle));
	}

	/** Only for data that no server got. Otherwise the server does this. */
	public void close() {
		resources.close();
	}

	/** The settings that matter to the world itself. The rest follows when the player presses Create. */
	public static LevelSettings levelSettings(WorldCreationUiState ui, GameRules rules) {
		return new LevelSettings(ui.getName(), GameType.SURVIVAL, ui.isHardcore(), ui.getDifficulty(), false, rules, ui.getSettings().dataConfiguration());
	}

	/** Copies the world's name, game mode and so on. The running world keeps its own game rules, which are equal. */
	public static void copySettings(WorldData from, WorldData to) {
		LevelSettings settings = from.getLevelSettings();
		((PrimaryLevelDataAccess) to).pneumono$setSettings(new LevelSettings(settings.levelName(), settings.gameType(), settings.hardcore(), settings.difficulty(),
				settings.allowCommands(), to.getGameRules(), settings.getDataConfiguration()));
	}

	public static WorldData worldData(WorldStem world) {
		return world.worldData();
	}

	/** All block and item tags are shared by the whole game, and belong to the data that was loaded last. This makes it this data again. */
	public void makeCurrent() {
		makeCurrent(managers);
	}

	/** The overworld, Nether and End of a normal new world. */
	public static WorldDimensions normalDimensions(WorldLoader.DataLoadContext data) {
		return WorldPresets.createNormalWorldDimensions(data.datapackWorldgen());
	}

	/** The same data, but with the list of data packs of another world that uses the same ones. */
	public static WorldLoader.DataLoadContext context(WorldLoader.DataLoadContext data, WorldDataConfiguration packs) {
		return new WorldLoader.DataLoadContext(data.resources(), packs, data.datapackWorldgen(), data.datapackDimensions());
	}

	public static void makeCurrent(ReloadableServerResources managers) {
		managers.updateStaticRegistryTags();
	}
}
