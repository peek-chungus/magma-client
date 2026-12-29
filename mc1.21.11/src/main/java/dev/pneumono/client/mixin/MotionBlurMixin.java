package dev.pneumono.client.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.pneumono.client.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class MotionBlurMixin {
	/** The world and hand are finished here, and the HUD is not drawn yet. */
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V", shift = At.Shift.AFTER))
	private void pneumono$motionBlur(CallbackInfo info) {
		RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
		Modules.MOTION_BLUR.render(target.width, target.height);
	}
}
