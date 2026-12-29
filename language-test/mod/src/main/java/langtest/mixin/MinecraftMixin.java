package langtest.mixin;

import langtest.Route;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	/** The end of the game loop, so the frame has already been handed to the graphics driver. */
	@Inject(method = "runTick", at = @At("RETURN"))
	private void langtest$frameDone(boolean advanceGameTime, CallbackInfo info) {
		Route.frameDone((Minecraft) (Object) this);
	}
}
