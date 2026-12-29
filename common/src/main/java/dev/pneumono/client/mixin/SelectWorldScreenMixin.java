package dev.pneumono.client.mixin;

import dev.pneumono.client.early.EarlyWorld;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.world.level.storage.LevelSummary;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SelectWorldScreen.class)
abstract class SelectWorldScreenMixin {
	/** The list calls this whenever another entry is picked, or none. */
	@Inject(method = "updateButtonStatus", at = @At("HEAD"))
	private void pneumono$picked(LevelSummary world, CallbackInfo info) {
		if (world != null) EarlyWorld.picked();
	}
}
