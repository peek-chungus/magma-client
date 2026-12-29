package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.OtherMods;
import dev.pneumono.client.platform.BlockFaces;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.feature.BlockModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Draws blocks that are not part of the ground with {@link BlockFaces}. */
@Mixin(BlockModelFeatureRenderer.class)
abstract class BlockFacesMixin {
	@Unique private static final boolean pneumono$CHANGED = OtherMods.change(BlockModelFeatureRenderer.class);

	@WrapOperation(method = "buildGroup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/BlockModelFeatureRenderer;putPartQuads(Lnet/minecraft/client/renderer/block/dispatch/BlockStateModelPart;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/QuadInstance;I[ILcom/mojang/blaze3d/vertex/VertexConsumer;)V"), require = 0)
	private void pneumono$write(BlockStateModelPart part, PoseStack.Pose pose, QuadInstance look, int color, int[] tints, VertexConsumer out, Operation<Void> draw, @Local(name = "submit") BlockModelFeatureRenderer.Submit submit) {
		if (pneumono$CHANGED || !BlockFaces.write(part, submit, out)) draw.call(part, pose, look, color, tints, out);
	}
}
