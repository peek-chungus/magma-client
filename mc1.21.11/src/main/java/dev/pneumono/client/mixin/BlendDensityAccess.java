package dev.pneumono.client.mixin;

import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Makes the land fit to chunks from an older version of the game. */
@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$BlendDensity")
public interface BlendDensityAccess {
	@Accessor("input") DensityFunction pneumono$number();
}
