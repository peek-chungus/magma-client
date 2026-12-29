package dev.pneumono.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.Modules;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
abstract class ScreenEffectRendererMixin {
	@Inject(method = "buildFireQuad", at = @At("HEAD"))
	private static void pneumono$lowFire(TextureAtlasSprite sprite, VertexConsumer builder, Matrix4f pose, CallbackInfo info) {
		if (Modules.LOW_FIRE.on()) pose.translate(0, -Modules.LOW_FIRE.drop.get().floatValue(), 0);
	}
}
