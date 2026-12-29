package dev.pneumono.client.mixin;

import dev.pneumono.client.ItemFaces;
import dev.pneumono.client.platform.MobPicture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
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
	@Shadow @Final private int tintIndex, lightEmission;
	@Shadow @Final private Direction direction;
	@Shadow @Final private TextureAtlasSprite sprite;
	@Unique private ItemFaces.Face pneumono$face;

	@Override
	public ItemFaces.Face pneumono$face() {
		if (pneumono$face == null) pneumono$face = new ItemFaces.Face(position0, position1, position2, position3,
				new long[] {turned(packedUV0), turned(packedUV1), turned(packedUV2), turned(packedUV3)}, sprite,
				sprite != null && ((MobPicture.Sprite) sprite.contents()).pneumono$solid(), direction, tintIndex, lightEmission);
		return pneumono$face;
	}

	/** This version has the two halves the other way round. */
	@Unique
	private static long turned(long picture) {
		return Long.rotateLeft(picture, 32);
	}
}
