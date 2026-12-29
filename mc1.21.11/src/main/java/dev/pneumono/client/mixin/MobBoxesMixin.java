package dev.pneumono.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.platform.MobBoxes;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Draws the boxes of a body part with {@link MobBoxes}. VulkanMod does the same at this place, so this has to come before it. */
@Mixin(value = ModelPart.class, priority = 900)
abstract class MobBoxesMixin {
	@Shadow @Final private List<ModelPart.Cube> cubes;

	@Inject(method = "compile", at = @At("HEAD"), cancellable = true, require = 0)
	private void pneumono$draw(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color, CallbackInfo info) {
		if (MobBoxes.draw(cubes, pose, out, light, overlay, color)) info.cancel();
	}
}
