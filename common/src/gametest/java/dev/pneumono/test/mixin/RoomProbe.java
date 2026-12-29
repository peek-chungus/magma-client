package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStackRenderState.LayerRenderState.class)
abstract class RoomProbe {
	@Inject(method = "<init>", at = @At("RETURN"))
	private void pneumono$count(ItemStackRenderState state, CallbackInfo info) {
		Work.rooms++;
	}
}
