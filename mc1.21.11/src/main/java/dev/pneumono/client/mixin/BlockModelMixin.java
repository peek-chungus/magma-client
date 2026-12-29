package dev.pneumono.client.mixin;

import dev.pneumono.client.ItemFaces;
import dev.pneumono.client.platform.BlockFaces;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.block.model.SingleVariant;
import net.minecraft.client.renderer.block.model.multipart.MultiPartModel;
import net.minecraft.client.resources.model.WeightedVariants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Remembers the faces of a block, for {@link BlockFaces}. */
@Mixin({SingleVariant.class, WeightedVariants.class, MultiPartModel.class})
abstract class BlockModelMixin implements BlockFaces.Model {
	@Unique private ItemFaces.Face[] pneumono$faces;
	@Unique private boolean pneumono$known;

	@Override
	public ItemFaces.Face[] pneumono$faces() {
		if (!pneumono$known) {
			pneumono$known = true;
			pneumono$faces = BlockFaces.of((BlockStateModel) this);
		}
		return pneumono$faces;
	}
}
