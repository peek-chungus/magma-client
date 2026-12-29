package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.platform.ArmorGlint;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the glint of armor with {@link ArmorGlint}. */
@Mixin(ModelFeatureRenderer.class)
abstract class ArmorGlintMixin {
	@WrapWithCondition(method = "renderModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V"), require = 0)
	private boolean pneumono$move(Model<?> model, Object state, @Local(argsOnly = true) SubmitNodeStorage.ModelSubmit<?> submit, @Local(argsOnly = true) VertexConsumer out) {
		return !ArmorGlint.ready(submit, out);
	}

	@WrapWithCondition(method = "renderModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", ordinal = 0), require = 0)
	private boolean pneumono$draw(Model<?> model, PoseStack poses, VertexConsumer to, int light, int overlay, int color, @Local(argsOnly = true) SubmitNodeStorage.ModelSubmit<?> submit, @Local(argsOnly = true) VertexConsumer out) {
		return !ArmorGlint.draw(submit, out);
	}

	@Inject(method = "renderModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", ordinal = 0, shift = At.Shift.AFTER), require = 0)
	private void pneumono$keep(CallbackInfo info, @Local(argsOnly = true) SubmitNodeStorage.ModelSubmit<?> submit, @Local(argsOnly = true) VertexConsumer out) {
		ArmorGlint.keep(submit, out);
	}
}
