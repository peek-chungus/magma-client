package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.MobBoxes;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Remembers the shape of a box, for {@link MobBoxes}. */
@Mixin(ModelPart.Cube.class)
abstract class BoxShapeMixin implements MobBoxes.Box {
	@Unique private MobBoxes.Shape pneumono$shape;

	@Override
	public MobBoxes.Shape pneumono$shape() {
		if (pneumono$shape == null) pneumono$shape = new MobBoxes.Shape((ModelPart.Cube) (Object) this);
		return pneumono$shape;
	}
}
