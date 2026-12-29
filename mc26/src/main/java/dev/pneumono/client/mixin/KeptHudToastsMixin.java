package dev.pneumono.client.mixin;

import dev.pneumono.client.KeptHud;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Popups belong to the HUD too, see {@link KeptHudPartsMixin}. */
@Mixin(ToastManager.class)
abstract class KeptHudToastsMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, order = 0)
	private void pneumono$leaveOut(CallbackInfo info) {
		if (KeptHud.again()) info.cancel();
	}
}
