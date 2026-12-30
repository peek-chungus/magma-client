package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.Ground;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$PureTransformer")
interface PureTransformerMixin extends Ground.OneNumber {
	@Shadow DensityFunction input();

	@Shadow double transform(double number);

	@Override
	default DensityFunction pneumono$number() {
		return input();
	}

	@Override
	default double pneumono$change(double number) {
		return transform(number);
	}
}
