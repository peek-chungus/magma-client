package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreativeModeTab.class)
abstract class CreativeModeTabMixin {
	@Inject(method = "buildContents", at = @At("HEAD"), cancellable = true)
	private void pneumono$alreadyFull(CallbackInfo info) {
		if (Modules.FEWER_FREEZES.tabsAreFull()) info.cancel();
	}
}
