package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.pneumono.client.Modules;
import org.joml.Matrix3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Sodium works out four times for every face of an item how it catches the light, once for each corner. It is nearly always the same. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.immediate.model.BakedModelEncoder", remap = false)
abstract class SodiumItemMixin {
	@WrapOperation(method = "writeQuadVertices*", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/api/math/MatrixHelper;transformNormal(Lorg/joml/Matrix3f;ZI)I"), require = 0)
	private static int pneumono$once(Matrix3f matrix, boolean trusted, int normal, Operation<Integer> transform,
			@Share("known") LocalBooleanRef known, @Share("from") LocalIntRef from, @Share("to") LocalIntRef to) {
		if (known.get() && normal == from.get()) return to.get();
		int turned = transform.call(matrix, trusted, normal);
		known.set(Modules.FAST_DRAWING.on());
		from.set(normal);
		to.set(turned);
		return turned;
	}
}
