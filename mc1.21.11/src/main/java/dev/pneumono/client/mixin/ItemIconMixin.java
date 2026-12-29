package dev.pneumono.client.mixin;

import dev.pneumono.client.TickCache;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class ItemIconMixin {
	/** The game redraws moving icons when this number changes, and uses it for nothing else. */
	@Inject(method = "incrementFrameNumber", at = @At("HEAD"), cancellable = true)
	private void pneumono$keepIcons(CallbackInfo info) {
		if (!TickCache.redrawIcons()) info.cancel();
	}
}
