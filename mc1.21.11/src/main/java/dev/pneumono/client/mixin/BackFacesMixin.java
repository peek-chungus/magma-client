package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.BackFaces;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

/** Leaves out the faces of items in the world that point away from you. See {@link BackFaces}. */
@Mixin(ItemFeatureRenderer.class)
abstract class BackFacesMixin {
	@Unique private final List<BakedQuad> pneumono$visible = new ArrayList<>();

	/** The first of two calls. The second draws the glowing outline, which shows both sides. */
	@ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeStorage$ItemSubmit;quads()Ljava/util/List;", ordinal = 0), require = 0)
	private List<BakedQuad> pneumono$facing(List<BakedQuad> quads, @Local SubmitNodeStorage.ItemSubmit submit) {
		// The glint is drawn on both sides in this version.
		if (submit.foilType() != ItemStackRenderState.FoilType.NONE || !submit.renderType().pipeline().isCull()) return quads;
		if (!BackFaces.start(submit.pose().pose())) return quads;
		pneumono$visible.clear();
		for (int i = 0, size = quads.size(); i < size; i++) {
			BakedQuad quad = quads.get(i);
			if (!BackFaces.hidden(quad.position0(), quad.position1(), quad.position2(), quad.position3())) pneumono$visible.add(quad);
		}
		return pneumono$visible;
	}
}
