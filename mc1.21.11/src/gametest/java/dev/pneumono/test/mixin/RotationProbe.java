package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Counts nothing next to Sodium, which does this without rotations. */
@Mixin(value = ModelPart.class, priority = 1200)
abstract class RotationProbe {
	@Unique private static Quaternionfc pneumono$last;

	@ModifyArg(method = "translateAndRotate", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V"), require = 0)
	private Quaternionfc pneumono$count(Quaternionfc rotation) {
		if (rotation != pneumono$last) Work.rotations++;
		pneumono$last = rotation;
		return rotation;
	}
}
