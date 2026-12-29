package langtest.mixin;

import langtest.Saver;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	/** The picture is complete, but not on the screen yet. */
	@Inject(method = "render", at = @At("RETURN"))
	private void langtest$takePicture(DeltaTracker time, boolean advanceGameTime, CallbackInfo info) {
		Saver.takePicture();
	}
}
