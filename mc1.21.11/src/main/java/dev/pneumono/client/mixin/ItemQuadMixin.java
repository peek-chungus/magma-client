package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.Modules;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Arrays;

/** The game makes two lists for every face of an item, with the shade and the light of its corners. In an item they are all the same. */
@Mixin(ItemRenderer.class)
abstract class ItemQuadMixin {
	@Unique private static final float[] pneumono$shade = {1, 1, 1, 1};
	@Unique private static final int[] pneumono$light = new int[4];

	@WrapOperation(method = "renderQuadList", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;putBulkData(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/renderer/block/model/BakedQuad;FFFFII)V"), require = 0)
	private static void pneumono$reuse(VertexConsumer to, PoseStack.Pose pose, BakedQuad quad, float red, float green, float blue, float alpha, int light, int overlay, Operation<Void> put) {
		if (!Modules.FAST_DRAWING.on()) {
			put.call(to, pose, quad, red, green, blue, alpha, light, overlay);
			return;
		}
		Arrays.fill(pneumono$light, light);
		to.putBulkData(pose, quad, pneumono$shade, red, green, blue, alpha, pneumono$light, overlay);
	}
}
