package dev.pneumono.test.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.test.LateHud;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class GuiProbe {
	@Inject(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
	private void pneumono$early(CallbackInfo info, @Local GuiGraphicsExtractor graphics) {
		if (LateHud.place == LateHud.Place.BEFORE_HUD) graphics.fill(40, 40, 72, 72, LateHud.COLOR);
	}
}
