package dev.pneumono.test.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.test.Parts;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets a test have the faces that are meant for the graphics card. */
@Mixin(RenderTypeFeatureRenderer.class)
abstract class CaughtProbe {
	@Inject(method = "getVertexBuilder", at = @At("HEAD"), cancellable = true)
	private void pneumono$catch(RenderType type, CallbackInfoReturnable<VertexConsumer> info) {
		if (Parts.caught != null) info.setReturnValue(Parts.caught.get(type));
	}
}
