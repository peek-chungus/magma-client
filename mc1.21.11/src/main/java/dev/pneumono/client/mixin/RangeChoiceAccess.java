package dev.pneumono.client.mixin;

import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** One of two numbers, and a third one decides which. */
@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$RangeChoice")
public interface RangeChoiceAccess {
	@Accessor("input") DensityFunction pneumono$number();

	@Accessor("minInclusive") double pneumono$from();

	@Accessor("maxExclusive") double pneumono$to();

	@Accessor("whenInRange") DensityFunction pneumono$inside();

	@Accessor("whenOutOfRange") DensityFunction pneumono$outside();
}
