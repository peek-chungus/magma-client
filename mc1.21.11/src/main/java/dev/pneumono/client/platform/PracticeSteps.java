package dev.pneumono.client.platform;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.List;
import java.util.function.Predicate;

/** What is different in this version about making the ground of a chunk with no world around it. */
public final class PracticeSteps {
	private static final int SEED = 1;

	public final PalettedContainerFactory containers;
	private final NoiseBasedChunkGenerator generator;
	private final RandomState random;
	private final Registry<Biome> biomes;
	private final LevelHeightAccessor height;
	private final StructureManager noStructures = new StructureManager(null, null, null) {
		@Override
		public List<StructureStart> startsForStructure(ChunkPos chunk, Predicate<Structure> matcher) {
			return List.of();
		}
	};

	public PracticeSteps(NoiseBasedChunkGenerator generator, HolderLookup.Provider data, RegistryAccess known, LevelHeightAccessor height) {
		this.generator = generator;
		this.height = height;
		biomes = known.lookupOrThrow(Registries.BIOME);
		containers = PalettedContainerFactory.create(known);
		random = RandomState.create(generator.generatorSettings().value(), data.lookupOrThrow(Registries.NOISE), SEED);
	}

	public static RegistrySetBuilder data() {
		return new RegistrySetBuilder();
	}

	public static Biome emptyBiome() {
		return new Biome.BiomeBuilder().temperature(0.8F).downfall(0.4F).specialEffects(new BiomeSpecialEffects.Builder().waterColor(0).build())
				.mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build();
	}

	public void placeBiomes(ProtoChunk chunk) {
		generator.createBiomes(random, Blender.empty(), noStructures, chunk).join();
	}

	public void makeGround(ProtoChunk chunk) {
		generator.fillFromNoise(Blender.empty(), random, noStructures, chunk).join();
		ChunkPos place = chunk.getPos();
		int left = place.getMinBlockX() >> 2, top = place.getMinBlockZ() >> 2;
		// There are no chunks next to this one, so whoever looks over the edge sees the other side of it
		BiomeManager near = new BiomeManager((x, y, z) -> chunk.getNoiseBiome(left + (x & 3), y, top + (z & 3)), BiomeManager.obfuscateSeed(SEED));
		generator.buildSurface(chunk, new WorldGenerationContext(generator, height), random, noStructures, near, biomes, Blender.empty());
	}
}
