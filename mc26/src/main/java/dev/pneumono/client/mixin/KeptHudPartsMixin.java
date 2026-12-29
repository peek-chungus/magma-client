package dev.pneumono.client.mixin;

import dev.pneumono.client.KeptHud;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Leaves out working out the HUD in frames that show the last one again, see {@link KeptHud}. The game still calls these methods, because
 * other mods add their own things around the calls, and that has to be noticed. The hooks of other mods in here come after this one.
 */
@Mixin(Hud.class)
abstract class KeptHudPartsMixin {
	@Inject(method = {"extractRenderState", "extractSavingIndicator", "extractDebugOverlay"}, at = @At("HEAD"), cancellable = true, order = 0)
	private void pneumono$leaveOut(CallbackInfo info) {
		if (KeptHud.again()) info.cancel();
	}
}
