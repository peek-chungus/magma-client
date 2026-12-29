package dev.pneumono.test.mixin;

import com.mojang.blaze3d.platform.Window;
import dev.pneumono.test.HalfwayTest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Window.class, priority = 500) // Before the test library, which cancels it.
abstract class SizeTimeProbe {
	@Inject(method = "onFramebufferResize", at = @At("HEAD"))
	private void pneumono$handle(CallbackInfo info) {
		HalfwayTest.handle("size");
	}
}
