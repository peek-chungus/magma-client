package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import dev.pneumono.client.visual.FullbrightChanged;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapRenderStateExtractorMixin {
	@Shadow private boolean needsUpdate;
	@Unique private final FullbrightChanged pneumono$changed = new FullbrightChanged();

	/** The game asks for new light once per tick, and never while it is paused. */
	@Inject(method = "extract", at = @At("HEAD"))
	private void pneumono$switchWhilePaused(LightmapRenderState state, float partialTicks, CallbackInfo info) {
		if (pneumono$changed.getAsBoolean()) needsUpdate = true;
	}

	/** Raises the ambient light. The Darkness effect is applied later by the game, so it still works. */
	@Inject(method = "extract", at = @At("TAIL"))
	private void pneumono$fullbright(LightmapRenderState state, float partialTicks, CallbackInfo info) {
		if (state.needsUpdate && Modules.FULLBRIGHT.on()) {
			float level = Modules.FULLBRIGHT.strength.get().floatValue() / 100;
			state.ambientColor = new Vector3f(level).max(state.ambientColor);
		}
	}
}
