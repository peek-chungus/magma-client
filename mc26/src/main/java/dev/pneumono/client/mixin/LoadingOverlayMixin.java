package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.Modules;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LoadingOverlay.class)
abstract class LoadingOverlayMixin {
	/** The fade has two steps of this many milliseconds. Loading is already done by then, but clicks are blocked until it ends. */
	@ModifyExpressionValue(method = "fadeOutAnim", at = @At(value = "CONSTANT", args = "floatValue=1000"))
	private float pneumono$shortFade(float normal) {
		return Modules.QUICK_START.on() ? Math.min(normal, 100) : normal;
	}
}
