package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/** The lists in the models never change, so one that can is a copy. */
@Mixin(ItemStackRenderState.LayerRenderState.class)
abstract class CopyProbe {
	@Shadow private List<BakedQuad> quads;

	@Inject(method = "submit", at = @At("HEAD"))
	private void pneumono$count(CallbackInfo info) {
		if (quads instanceof ArrayList && !quads.isEmpty()) Work.copies++;
	}
}
