package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.Benchmark;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Camera.class)
abstract class CameraMixin {
	@ModifyExpressionValue(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
	private float pneumono$benchmarkYaw(float yaw) {
		return Benchmark.yaw(yaw);
	}

	@ModifyExpressionValue(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
	private float pneumono$benchmarkPitch(float pitch) {
		return Benchmark.pitch(pitch);
	}
}
