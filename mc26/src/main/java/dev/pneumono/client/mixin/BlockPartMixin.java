package dev.pneumono.client.mixin;

import dev.pneumono.client.ItemFaces;
import dev.pneumono.client.platform.BlockFaces;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Remembers the faces of a part of a block, for {@link BlockFaces}. */
@Mixin(SimpleModelWrapper.class)
abstract class BlockPartMixin implements BlockFaces.Part {
	@Shadow @Final private QuadCollection quads;
	@Unique private ItemFaces.Face[] pneumono$faces;
	@Unique private boolean pneumono$known;

	@Override
	public ItemFaces.Face[] pneumono$faces() {
		if (!pneumono$known) {
			pneumono$known = true;
			pneumono$faces = BlockFaces.of(quads);
		}
		return pneumono$faces;
	}
}
