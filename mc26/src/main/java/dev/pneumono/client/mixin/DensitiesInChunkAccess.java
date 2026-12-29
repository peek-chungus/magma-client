package dev.pneumono.client.mixin;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Numbers that the game has worked out for all blocks of a chunk at once. */
@Mixin(targets = "net.minecraft.world.level.levelgen.material.MaterialRuleContext$PrefillableDensityGetter")
public interface DensitiesInChunkAccess {
	@Accessor("prefillBuffer")
	DensityBuffer pneumono$numbers();

	@Accessor("prefillVolume")
	DensityVolume pneumono$blocks();
}
