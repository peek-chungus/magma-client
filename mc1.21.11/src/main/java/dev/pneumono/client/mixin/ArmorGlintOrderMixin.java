package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.platform.ArmorGlint;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link ArmorGlint} what will be drawn. */
@Mixin(SubmitNodeCollection.class)
abstract class ArmorGlintOrderMixin {
	@Inject(method = "submitModel", at = @At("RETURN"), require = 0)
	private void pneumono$add(CallbackInfo info, @Local SubmitNodeStorage.ModelSubmit<?> submit, @Local(argsOnly = true) RenderType type) {
		ArmorGlint.add(submit, type);
	}
}
