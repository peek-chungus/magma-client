package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.BackFaces;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

/** Leaves out the faces of items in the world that point away from you. See {@link BackFaces}. */
@Mixin(ItemFeatureRenderer.class)
abstract class BackFacesMixin {
	@Unique private final List<BakedQuad> pneumono$visible = new ArrayList<>();

	@ModifyExpressionValue(method = "prepareMainSubmit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/ItemFeatureRenderer$Submit;quads()Ljava/util/List;"), require = 0)
	private List<BakedQuad> pneumono$facing(List<BakedQuad> quads, @Local(argsOnly = true) ItemFeatureRenderer.Submit submit) {
		if (!BackFaces.start(submit.pose().pose())) return quads;
		pneumono$visible.clear();
		for (int i = 0, size = quads.size(); i < size; i++) {
			BakedQuad quad = quads.get(i);
			// The glint is part of the same drawing here, so one check covers it.
			boolean culled = ((RenderTypeAccessor) quad.materialInfo().itemRenderType()).pneumono$pipeline().isCull();
			if (!culled || !BackFaces.hidden(quad.position0(), quad.position1(), quad.position2(), quad.position3())) pneumono$visible.add(quad);
		}
		return pneumono$visible;
	}
}
