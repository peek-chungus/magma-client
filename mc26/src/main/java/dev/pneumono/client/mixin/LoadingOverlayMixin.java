package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(LoadingOverlay.class)
abstract class LoadingOverlayMixin {
	/** The fade has two steps of this many milliseconds. Loading is already done by then, but clicks are blocked until it ends. */
	@ModifyConstant(method = "fadeOutAnim", constant = @Constant(floatValue = 1000))
	private float pneumono$shortFade(float normal) {
		return Modules.QUICK_START.on() ? 100 : normal;
	}
}
