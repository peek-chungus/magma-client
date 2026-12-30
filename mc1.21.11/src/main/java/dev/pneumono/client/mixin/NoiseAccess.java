package dev.pneumono.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$Noise")
public interface NoiseAccess {
	/** With zero here, the noise is the same at every height. */
	@Accessor("yScale") double pneumono$height();
}
