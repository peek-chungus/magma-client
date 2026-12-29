package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.ItemShape;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Lets an item borrow the faces of its model. See {@link ItemModelMixin}. */
@Mixin(ItemStackRenderState.LayerRenderState.class)
abstract class ItemShapeMixin implements ItemShape {
	@Shadow @Final @Mutable private List<BakedQuad> quads;
	/** The list that belongs here, while a borrowed one is in its place. */
	@Unique private List<BakedQuad> pneumono$own;

	@Override
	public void pneumono$share(List<BakedQuad> faces) {
		if (pneumono$own == null) pneumono$own = quads;
		quads = faces;
	}

	/** Whoever asks for the list may change it, so this needs a copy after all. */
	@Inject(method = "prepareQuadList", at = @At("HEAD"))
	private void pneumono$copy(CallbackInfoReturnable<List<BakedQuad>> info) {
		if (pneumono$own == null) return;
		pneumono$own.addAll(quads);
		quads = pneumono$own;
		pneumono$own = null;
	}

	@Inject(method = "clear", at = @At("HEAD"))
	private void pneumono$giveBack(CallbackInfo info) {
		if (pneumono$own == null) return;
		quads = pneumono$own;
		pneumono$own = null;
	}
}
