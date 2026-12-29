package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.BackFaces;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tells {@link BackFaces} when the world is drawn, and not a menu or the hand. */
@Mixin(LevelRenderer.class)
abstract class BackFacesLevelMixin {
	@WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;renderAllFeatures()V"), require = 0)
	private void pneumono$world(FeatureRenderDispatcher dispatcher, Operation<Void> render) {
		BackFaces.inWorld = true;
		try {
			render.call(dispatcher);
		} finally {
			BackFaces.inWorld = false;
		}
	}
}
