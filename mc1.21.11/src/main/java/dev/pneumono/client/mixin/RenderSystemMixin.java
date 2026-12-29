package dev.pneumono.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.pneumono.client.platform.NewestMouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderSystem.class)
abstract class RenderSystemMixin {
	@Inject(method = "pollEvents", at = @At("HEAD"))
	private static void pneumono$catchUp(CallbackInfo info) {
		NewestMouse.catchUp();
	}
}
