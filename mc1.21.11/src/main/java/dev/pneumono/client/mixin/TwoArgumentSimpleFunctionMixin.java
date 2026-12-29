package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.Ground;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$TwoArgumentSimpleFunction")
interface TwoArgumentSimpleFunctionMixin extends Ground.TwoNumbers {
	@Shadow DensityFunction argument1();

	@Shadow DensityFunction argument2();

	@Override
	default DensityFunction pneumono$first() {
		return argument1();
	}

	@Override
	default DensityFunction pneumono$second() {
		return argument2();
	}
}
