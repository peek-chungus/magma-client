package dev.pneumono.test.mixin;

import dev.pneumono.test.HalfwayTest;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class ButtonTimeProbe {
	@Inject(method = "onButton", at = @At("HEAD"))
	private void pneumono$handle(long window, MouseButtonInfo button, int action, CallbackInfo info) {
		HalfwayTest.handle("button");
	}
}
