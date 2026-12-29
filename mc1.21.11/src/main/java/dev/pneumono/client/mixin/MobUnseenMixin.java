package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.platform.MobBoxes;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the buffer how its mobs will be drawn, so that {@link MobBoxes} knows what you can't see. Every drawing gets a new buffer. */
@Mixin(ModelFeatureRenderer.class)
abstract class MobUnseenMixin {
	@Inject(method = "renderModel", at = @At("HEAD"), require = 0)
	private void pneumono$look(CallbackInfo info, @Local(argsOnly = true) RenderType type, @Local(argsOnly = true) VertexConsumer out) {
		if (out instanceof MobBoxes.Room room && room.pneumono$unseen() == null) room.pneumono$unseen(MobBoxes.Unseen.of(type));
	}
}
