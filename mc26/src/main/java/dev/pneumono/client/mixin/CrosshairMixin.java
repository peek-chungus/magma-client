package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Swaps only the picture, so the game still decides when there is a crosshair and draws the attack indicator. */
@Mixin(Hud.class)
abstract class CrosshairMixin {
	@WrapOperation(method = "extractCrosshair", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
	private void pneumono$crosshair(GuiGraphicsExtractor graphics, GuiPipeline pipeline, Identifier sprite, int x, int y, int width, int height, Operation<Void> blit) {
		if (Modules.CROSSHAIR.on()) Modules.CROSSHAIR.drawOnScreen(new Draw(graphics));
		else blit.call(graphics, pipeline, sprite, x, y, width, height);
	}
}
