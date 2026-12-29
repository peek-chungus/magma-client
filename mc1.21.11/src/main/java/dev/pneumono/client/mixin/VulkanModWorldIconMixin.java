package dev.pneumono.client.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.pneumono.client.PneumonoClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;

/**
 * Shortly after a new world starts, the game takes its picture for the world list, once and for good. Minimized, VulkanMod draws on a
 * tiny stand-in, so this waits for the window to come back. The game asks again every second. Without VulkanMod the sizes are always
 * the same.
 */
@Mixin(GameRenderer.class)
abstract class VulkanModWorldIconMixin {
	@Shadow @Final private Minecraft minecraft;

	@Inject(method = "takeAutoScreenshot", at = @At("HEAD"), cancellable = true)
	private void pneumono$waitForTheWindow(Path file, CallbackInfo info) {
		RenderTarget target = minecraft.getMainRenderTarget();
		GpuTexture picture = target.getColorTexture();
		if (picture != null && !PneumonoClient.BASELINE && (picture.getWidth(0) != target.width || picture.getHeight(0) != target.height)) info.cancel();
	}
}
