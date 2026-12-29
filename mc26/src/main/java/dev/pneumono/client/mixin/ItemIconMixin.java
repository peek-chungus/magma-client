package dev.pneumono.client.mixin;

import dev.pneumono.client.TickCache;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class ItemIconMixin {
	/**
	 * The game throws away moving icons after every frame. Keeping them until the next redraw is due shows the same picture again.
	 * ImmediatelyFast wipes its own store of moving icons after this method. That has to wait too, or they are gone in between.
	 */
	@Inject(method = "endFrame", at = @At("HEAD"), cancellable = true)
	private void pneumono$keepIcons(CallbackInfo info) {
		if (!TickCache.redrawIcons()) info.cancel();
	}
}
