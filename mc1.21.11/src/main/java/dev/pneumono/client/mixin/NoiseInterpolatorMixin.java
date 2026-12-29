package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.Ground;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(NoiseChunk.NoiseInterpolator.class)
abstract class NoiseInterpolatorMixin implements Ground.Corners {
	@Shadow double[][] slice0;
	@Shadow double[][] slice1;
	@Shadow private double noise000;
	@Shadow private double noise001;
	@Shadow private double noise100;
	@Shadow private double noise101;
	@Shadow private double noise010;
	@Shadow private double noise011;
	@Shadow private double noise110;
	@Shadow private double noise111;

	@Shadow
	protected abstract double[][] allocateSlice(int layers, int boxes);

	@Shadow
	abstract void updateForY(double y);

	@Shadow
	abstract void updateForX(double x);

	@Shadow
	abstract void updateForZ(double z);

	@Override
	public double pneumono$lowest() {
		return Math.min(Math.min(Math.min(noise000, noise001), Math.min(noise100, noise101)), Math.min(Math.min(noise010, noise011), Math.min(noise110, noise111)));
	}

	@Override
	public double pneumono$highest() {
		return Math.max(Math.max(Math.max(noise000, noise001), Math.max(noise100, noise101)), Math.max(Math.max(noise010, noise011), Math.max(noise110, noise111)));
	}

	@Override
	public void pneumono$mix(double x, double y, double z) {
		updateForY(y);
		updateForX(x);
		updateForZ(z);
	}

	@Override
	public void pneumono$makeRoom(int layers, int boxes) {
		slice0 = allocateSlice(layers, boxes);
		slice1 = allocateSlice(layers, boxes);
	}
}
