package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapRenderStateExtractorMixin {
	/** Raises the ambient light. The Darkness effect is applied later by the game, so it still works. */
	@Inject(method = "extract", at = @At("TAIL"))
	private void pneumono$fullbright(LightmapRenderState state, float partialTicks, CallbackInfo info) {
		if (state.needsUpdate && Modules.FULLBRIGHT.on()) {
			float level = Modules.FULLBRIGHT.strength.get().floatValue() / 100;
			state.ambientColor = new Vector3f(level).max(state.ambientColor);
		}
	}
}
