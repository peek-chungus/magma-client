package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Modules;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every player and mob gets room for the items it could hold or wear, in every frame. Most have none, so this waits for the first item. */
@Mixin(ItemStackRenderState.class)
abstract class ItemRoomMixin {
	/** Stands where the room will be. Nothing is ever put into it. */
	@Unique private static final ItemStackRenderState.LayerRenderState pneumono$later = new ItemStackRenderState().new LayerRenderState();
	@Shadow private int activeLayerCount;
	@Shadow private ItemStackRenderState.LayerRenderState[] layers;

	@WrapOperation(method = "<init>", at = @At(value = "NEW", target = "(Lnet/minecraft/client/renderer/item/ItemStackRenderState;)Lnet/minecraft/client/renderer/item/ItemStackRenderState$LayerRenderState;"), require = 0)
	private ItemStackRenderState.LayerRenderState pneumono$wait(ItemStackRenderState state, Operation<ItemStackRenderState.LayerRenderState> make) {
		return pneumono$later != null && Modules.FAST_DRAWING.on() ? pneumono$later : make.call(state);
	}

	@Inject(method = "newLayer", at = @At("HEAD"))
	private void pneumono$make(CallbackInfoReturnable<ItemStackRenderState.LayerRenderState> info) {
		if (activeLayerCount < layers.length && layers[activeLayerCount] == pneumono$later) {
			layers[activeLayerCount] = ((ItemStackRenderState) (Object) this).new LayerRenderState();
		}
	}
}
