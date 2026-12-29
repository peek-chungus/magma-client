package dev.pneumono.client.mixin;

import dev.pneumono.client.ItemFaces;
import dev.pneumono.client.OtherMods;
import dev.pneumono.client.platform.BlockFaces;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.block.model.BlockStateModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Takes the game's own way for models that always look the same, see {@link BlockFaces}. Fabric replaces it, so this has to come after Fabric. */
@Mixin(value = BlockStateModelWrapper.class, priority = 1100)
abstract class BlockModelMixin {
	@Unique private static final boolean pneumono$CHANGED = OtherMods.change(BlockStateModelWrapper.class);
	/** The game never uses another one here. */
	@Unique private static final long pneumono$SEED = 42;
	@Shadow @Final private BlockStateModel model;
	@Shadow @Final private Matrix4fc transformation;
	@Unique private List<BlockStateModelPart> pneumono$parts;
	@Unique private boolean pneumono$known, pneumono$seeThrough;

	@Shadow
	private void updateTints(BlockModelRenderState output, BlockState block) {}

	@Inject(method = "update", at = @At("HEAD"), cancellable = true, require = 0)
	private void pneumono$plain(BlockModelRenderState output, BlockState block, BlockDisplayContext context, long seed, CallbackInfo info) {
		if (pneumono$CHANGED || !ItemFaces.on() || seed != pneumono$SEED) return;
		if (!pneumono$known) {
			pneumono$known = true;
			pneumono$parts = BlockFaces.parts(model, seed);
			if (pneumono$parts != null) for (BlockStateModelPart part : pneumono$parts) pneumono$seeThrough |= (part.materialFlags() & BakedQuad.FLAG_TRANSLUCENT) != 0;
		}
		if (pneumono$parts == null) return;
		output.setupModel(transformation, pneumono$seeThrough).addAll(pneumono$parts);
		updateTints(output, block);
		info.cancel();
	}
}
