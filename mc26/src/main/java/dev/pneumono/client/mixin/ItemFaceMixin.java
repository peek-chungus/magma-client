package dev.pneumono.client.mixin;

import dev.pneumono.client.ItemFaces;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Remembers the numbers of a face, for {@link ItemFaces}. */
@Mixin(BakedQuad.class)
abstract class ItemFaceMixin implements ItemFaces.Quad {
	@Shadow @Final private Vector3fc position0, position1, position2, position3;
	@Shadow @Final private long packedUV0, packedUV1, packedUV2, packedUV3;
	@Shadow @Final private Direction direction;
	@Shadow @Final private BakedQuad.MaterialInfo materialInfo;
	@Unique private ItemFaces.Face pneumono$face;

	@Override
	public ItemFaces.Face pneumono$face() {
		if (pneumono$face == null) pneumono$face = new ItemFaces.Face(position0, position1, position2, position3, new long[] {packedUV0, packedUV1, packedUV2, packedUV3},
				direction, materialInfo.tintIndex(), materialInfo.lightEmission(), materialInfo.sprite().contents().isAnimated());
		return pneumono$face;
	}
}
