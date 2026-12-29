package dev.pneumono.client.mixin;

import dev.pneumono.client.BackFaces;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Remembers which way a face points, for {@link BackFaces}. */
@Mixin(BakedQuad.class)
abstract class FacePlaneMixin implements BackFaces.Face {
	@Shadow @Final private Vector3fc position0, position1, position2, position3;
	@Unique private BackFaces.Plane pneumono$plane;

	@Override
	public BackFaces.Plane pneumono$plane() {
		if (pneumono$plane == null) pneumono$plane = new BackFaces.Plane(position0, position1, position2, position3);
		return pneumono$plane;
	}
}
