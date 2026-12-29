package dev.pneumono.test.mixin;

import dev.pneumono.client.platform.NewestMouse;
import dev.pneumono.test.MouseAge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NewestMouse.class)
abstract class NewestMouseProbe {
	@Inject(method = "read", at = @At("RETURN"))
	private static void pneumono$read(CallbackInfo info) {
		MouseAge.onRead();
	}
}
