package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.client.resources.language.ClientLanguage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLanguage.class)
abstract class OrderProbe {
	@Inject(method = "getVisualOrder", at = @At("HEAD"))
	private void pneumono$count(CallbackInfoReturnable<?> info) {
		Work.orders++;
	}
}
