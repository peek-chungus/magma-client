package dev.pneumono.client.mixin;

import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Adds and takes away ground around buildings. */
@Mixin(Beardifier.class)
public interface BeardifierAccess {
	/** Everything outside of it stays as it is. */
	@Accessor("affectedBox") @Nullable BoundingBox pneumono$around();
}
