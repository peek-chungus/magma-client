package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.ArmorGlint;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Without this, the memory for {@link ArmorGlint} would keep growing. */
@Mixin(FeatureRenderDispatcher.class)
abstract class ArmorGlintRoundMixin {
	@Inject(method = "renderAllFeatures", at = @At("HEAD"))
	private void pneumono$start(CallbackInfo info) {
		ArmorGlint.newRound();
	}
}
