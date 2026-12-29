package langtest.mixin;

import langtest.Route;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightTexture.class)
abstract class LightTextureMixin {
	/** Torches and lava flicker. While the views get saved, they all have to be lit the same. */
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void langtest$steady(CallbackInfo info) {
		if (Route.steadyLight) info.cancel();
	}
}
