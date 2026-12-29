package dev.pneumono.test.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.pneumono.test.Events;
import dev.pneumono.test.HalfwayTest;
import dev.pneumono.test.MouseAge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderSystem.class)
abstract class RenderSystemProbe {
	@Inject(method = "flipFrame", at = @At("HEAD"))
	private static void pneumono$drawn(CallbackInfo info) {
		HalfwayTest.inFrame = false;
	}

	@Inject(method = "pollEvents", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwPollEvents()V", shift = At.Shift.AFTER, remap = false))
	private static void pneumono$input(CallbackInfo info) {
		Events.take();
	}

	@Inject(method = "pollEvents", at = @At("RETURN"))
	private static void pneumono$read(CallbackInfo info) {
		MouseAge.onRead();
	}
}
