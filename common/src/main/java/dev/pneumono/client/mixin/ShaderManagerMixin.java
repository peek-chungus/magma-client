package dev.pneumono.client.mixin;

import dev.pneumono.client.PackShaders;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderManager.class)
abstract class ShaderManagerMixin {
	@Inject(method = "apply", at = @At("HEAD"))
	private void pneumono$newShaders(CallbackInfo info) {
		PackShaders.forget();
	}
}
