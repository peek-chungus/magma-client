package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.Draw;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Swaps only the picture, so the game still decides when there is a crosshair and draws the attack indicator. */
@Mixin(Gui.class)
abstract class CrosshairMixin {
	@WrapOperation(method = "renderCrosshair", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
	private void pneumono$crosshair(GuiGraphics graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height, Operation<Void> blit) {
		if (Modules.CROSSHAIR.on()) Modules.CROSSHAIR.drawOnScreen(new Draw(graphics));
		else blit.call(graphics, pipeline, sprite, x, y, width, height);
	}
}
