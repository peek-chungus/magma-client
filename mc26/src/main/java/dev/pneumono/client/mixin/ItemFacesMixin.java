package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.pneumono.client.BackFaces;
import dev.pneumono.client.Corners;
import dev.pneumono.client.ItemFaces;
import dev.pneumono.client.OtherMods;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

/** Draws items with {@link ItemFaces}. */
@Mixin(ItemFeatureRenderer.class)
abstract class ItemFacesMixin extends RenderTypeFeatureRenderer<ItemFeatureRenderer.Submit> {
	@Unique private static final boolean pneumono$CHANGED = OtherMods.change(ItemFeatureRenderer.class);
	/** What the game has to draw itself. */
	@Unique private final List<BakedQuad> pneumono$left = new ArrayList<>();

	@ModifyExpressionValue(method = "prepareMainSubmit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/ItemFeatureRenderer$Submit;quads()Ljava/util/List;"), require = 0)
	private List<BakedQuad> pneumono$write(List<BakedQuad> quads, @Local(argsOnly = true) ItemFeatureRenderer.Submit submit) {
		if (pneumono$CHANGED || !ItemFaces.on() || submit.foilType() == ItemStackRenderState.FoilType.SPECIAL) return quads;
		int size = quads.size();
		for (int i = 0; i < size; i++) if (pneumono$face(quads.get(i)).moves()) return quads;
		boolean start = BackFaces.start(submit.pose().pose()), glint = submit.foilType() != ItemStackRenderState.FoilType.NONE;
		pneumono$left.clear();
		for (int from = 0, to = 0; from < size; from = to) {
			// Only the parts of an item that you can partly see through are drawn in another way than the rest.
			RenderType type = pneumono$type(quads.get(from), glint);
			RenderPipeline pipeline = ((RenderTypeAccessor) type).pneumono$pipeline();
			boolean culled = start && pipeline.isCull() && pipeline.getLocation().getNamespace().equals("minecraft");
			for (; to < size && pneumono$type(quads.get(to), glint) == type; to++) ItemFaces.add(pneumono$face(quads.get(to)), culled);
			if (!ItemFaces.any()) continue;
			if (getVertexBuilder(type) instanceof Corners.Room room && room.pneumono$corner() == Corners.WHOLE) {
				ItemFaces.write(room, submit.pose(), submit.lightCoords(), submit.overlayCoords(), submit.tintLayers());
			} else {
				ItemFaces.clear();
				pneumono$left.addAll(quads.subList(from, to));
			}
		}
		return pneumono$left;
	}

	@Unique
	private static RenderType pneumono$type(BakedQuad quad, boolean glint) {
		return glint ? quad.materialInfo().itemGlintRenderType() : quad.materialInfo().itemRenderType();
	}

	@Unique
	private static ItemFaces.Face pneumono$face(BakedQuad quad) {
		return ((ItemFaces.Quad) (Object) quad).pneumono$face();
	}
}
