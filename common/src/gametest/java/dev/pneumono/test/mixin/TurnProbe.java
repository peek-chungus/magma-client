package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import org.joml.Matrix3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sodium turns the direction of a face here, to see how it catches the light. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.api.math.MatrixHelper", remap = false)
abstract class TurnProbe {
	@Inject(method = "transformNormal(Lorg/joml/Matrix3f;ZI)I", at = @At("HEAD"))
	private static void pneumono$count(Matrix3f matrix, boolean trusted, int normal, CallbackInfoReturnable<Integer> info) {
		Work.turns++;
	}
}
