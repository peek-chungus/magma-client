package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.pneumono.client.PneumonoClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fixes screenshots in VulkanMod 0.6.8 while its picture has another size than the game thinks. It read the picture with the game's
 * size, so the rows did not line up and the rest was old memory. That is so while the window is minimized, because VulkanMod then
 * draws on a tiny stand-in, and in tests that ask for a window larger than the screen.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.util.ScreenshotUtil", remap = false, priority = 1100) // Beryl replaces the method, so come after it
abstract class VulkanModScreenshotMixin {
	@ModifyExpressionValue(method = "takeScreenshot", at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;width:I", remap = true), require = 0)
	private static int pneumono$width(int asked, @Local(argsOnly = true) RenderTarget target) {
		GpuTexture picture = target.getColorTexture();
		return picture == null || PneumonoClient.BASELINE ? asked : picture.getWidth(0);
	}

	@ModifyExpressionValue(method = "takeScreenshot", at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;height:I", remap = true), require = 0)
	private static int pneumono$height(int asked, @Local(argsOnly = true) RenderTarget target) {
		GpuTexture picture = target.getColorTexture();
		return picture == null || PneumonoClient.BASELINE ? asked : picture.getHeight(0);
	}
}
