package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.ItemShape;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.BlockModelWrapper;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Collection;
import java.util.List;

/** The game copies all faces of an item twice for every item in every frame, although the list in its model never changes. */
@Mixin(BlockModelWrapper.class)
abstract class ItemModelMixin {
	@WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Ljava/util/List;addAll(Ljava/util/Collection;)Z"), require = 0)
	private boolean pneumono$borrow(List<BakedQuad> own, Collection<BakedQuad> faces, Operation<Boolean> copy, @Local ItemStackRenderState.LayerRenderState layer) {
		if (!Modules.FAST_DRAWING.on() || !own.isEmpty() || !(faces instanceof List<BakedQuad> list)) return copy.call(own, faces);
		((ItemShape) layer).pneumono$share(list);
		return true;
	}
}
