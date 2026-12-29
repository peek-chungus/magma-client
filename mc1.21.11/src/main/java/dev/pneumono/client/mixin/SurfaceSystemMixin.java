package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.pneumono.client.platform.GroundCover;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Covers the ground of a chunk with grass, sand and so on. Every dimension of a world has one of these. */
@Mixin(SurfaceSystem.class)
abstract class SurfaceSystemMixin implements GroundCover.Keeper {
	@Unique private volatile GroundCover pneumono$cover;

	@Override
	public GroundCover pneumono$cover() {
		return pneumono$cover;
	}

	@Override
	public void pneumono$keep(GroundCover cover) {
		pneumono$cover = cover;
	}

	@WrapMethod(method = "buildSurface")
	private void pneumono$askOnlyWhatMatters(RandomState random, BiomeManager biomes, Registry<Biome> registry, boolean biomesAtZero, WorldGenerationContext heights, ChunkAccess chunk, NoiseChunk noises, SurfaceRules.RuleSource rules, Operation<Void> all) {
		GroundCover cover = GroundCover.of((SurfaceSystem) (Object) this, random, heights, rules, chunk);
		if (cover != null) cover.build(biomes, biomesAtZero, chunk, noises);
		else all.call(random, biomes, registry, biomesAtZero, heights, chunk, noises, rules);
	}
}
