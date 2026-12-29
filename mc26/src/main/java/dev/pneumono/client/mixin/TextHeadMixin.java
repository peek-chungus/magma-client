package dev.pneumono.client.mixin;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.pneumono.client.PneumonoClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Text can have a player's head in it, on some servers and with mods like Chat Heads. The game looks up the picture of the skin once and
 * keeps it. The normal skins are loaded again with everything else (F3+T, a resource pack), and then the old picture is gone. Drawing it
 * crashed the game on Vulkan.
 */
@Mixin(targets = "net.minecraft.client.renderer.PlayerSkinRenderCache$RenderInfo")
abstract class TextHeadMixin {
	@Shadow
	private GpuTextureView textureView;

	@Inject(method = "textureView", at = @At("HEAD"))
	private void pneumono$lookAgain(CallbackInfoReturnable<GpuTextureView> info) {
		if (textureView != null && textureView.isClosed() && !PneumonoClient.BASELINE) textureView = null;
	}
}
