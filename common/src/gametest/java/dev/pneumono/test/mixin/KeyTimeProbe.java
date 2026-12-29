package dev.pneumono.test.mixin;

import dev.pneumono.test.HalfwayTest;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyTimeProbe {
	@Inject(method = "keyPress", at = @At("HEAD"))
	private void pneumono$handle(long window, int action, KeyEvent event, CallbackInfo info) {
		HalfwayTest.handle("key");
	}
}
