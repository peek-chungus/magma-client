package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.GroundCover;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Every dimension of a world has one of these. */
@Mixin(MaterialSystem.class)
abstract class MaterialSystemMixin implements GroundCover.Keeper {
	@Unique private volatile GroundCover pneumono$cover;

	@Override
	public GroundCover pneumono$cover() {
		return pneumono$cover;
	}

	@Override
	public void pneumono$keep(GroundCover cover) {
		pneumono$cover = cover;
	}
}
