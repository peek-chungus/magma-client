package dev.pneumono.client.early;

import com.mojang.serialization.Lifecycle;
import dev.pneumono.client.platform.PracticeSteps;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.NoiseData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouterData;

import java.lang.reflect.Field;
import java.util.stream.Stream;

/** Makes the ground of single chunks with no world around them, from the numbers that are built into the game. */
final class PracticeLand {
	private static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(-64, 384);

	private final PracticeSteps steps;

	PracticeLand() {
		RegistryAccess known = new RegistryAccess.ImmutableRegistryAccess(Stream.concat(BuiltInRegistries.REGISTRY.stream(), Stream.of(emptyBiomes())).toList());
		HolderLookup.Provider data = PracticeSteps.data()
				.add(Registries.NOISE, NoiseData::bootstrap)
				.add(Registries.DENSITY_FUNCTION, NoiseRouterData::bootstrap)
				.add(Registries.NOISE_SETTINGS, NoiseGeneratorSettings::bootstrap)
				.build(known);
		var places = Holder.direct(new MultiNoiseBiomeSourceParameterList(MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD, known.lookupOrThrow(Registries.BIOME)));
		var settings = data.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
		steps = new PracticeSteps(new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(places), settings), data, known, HEIGHT);
	}

	/** Only their names matter here: which one is where, and what the ground looks like there. */
	@SuppressWarnings("unchecked")
	private static Registry<Biome> emptyBiomes() {
		MappedRegistry<Biome> biomes = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
		for (Field field : Biomes.class.getFields()) {
			try {
				if (field.get(null) instanceof ResourceKey<?> key) Registry.register(biomes, (ResourceKey<Biome>) key, PracticeSteps.emptyBiome());
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
		return biomes.freeze();
	}

	ProtoChunk make(ChunkPos place) {
		ProtoChunk chunk = new ProtoChunk(place, UpgradeData.EMPTY, HEIGHT, steps.containers, null);
		steps.placeBiomes(chunk);
		chunk.setPersistedStatus(ChunkStatus.BIOMES);
		steps.makeGround(chunk);
		return chunk;
	}
}
