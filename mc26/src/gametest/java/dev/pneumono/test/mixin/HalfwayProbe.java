package dev.pneumono.test.mixin;

import dev.pneumono.test.HalfwayTest;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class HalfwayProbe {
	@Inject(method = "runTick", at = @At("HEAD"))
	private void pneumono$begin(CallbackInfo info) {
		HalfwayTest.inFrame = true;
	}

	@Inject(method = "renderFrame", at = @At("RETURN"))
	private void pneumono$end(CallbackInfo info) {
		HalfwayTest.inFrame = false;
	}
}
