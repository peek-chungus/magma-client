package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Modules;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game makes a new rotation for every turned body part in every frame, and only needs it for a moment. Sodium replaces the whole
 * method with one that needs none. This has to come after Sodium then, or the game does not start.
 */
@Mixin(value = ModelPart.class, priority = 1100)
abstract class ModelPartMixin {
	@Unique private static final Quaternionf pneumono$rotation = new Quaternionf();

	@WrapOperation(method = "translateAndRotate", at = @At(value = "NEW", target = "()Lorg/joml/Quaternionf;"), require = 0)
	private Quaternionf pneumono$reuse(Operation<Quaternionf> make) {
		return Modules.FAST_DRAWING.on() ? pneumono$rotation.identity() : make.call();
	}
}
