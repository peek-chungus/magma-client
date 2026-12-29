package dev.pneumono.client.mixin.vulkan;

import dev.pneumono.client.Modules;
import net.vulkanmod.render.chunk.buffer.DrawBuffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** New land fades in. VulkanMod works out how far for 512 parts of the world at a time, twice in every frame. This does it 250 times a second. */
@Mixin(value = DrawBuffers.class, remap = false)
abstract class DrawBuffersMixin {
	@Unique private static final int MILLIS = 4;
	@Shadow long latestBuildTime;
	@Shadow long lastFadeUpdate;

	@Inject(method = "updateFadeUniform", at = @At("HEAD"), cancellable = true)
	private void pneumono$inSteps(long time, int length, float speed, CallbackInfo info) {
		long passed = time - lastFadeUpdate;
		if (passed >= 0 && passed < MILLIS && latestBuildTime < lastFadeUpdate && Modules.FAST_DRAWING.on()) info.cancel();
	}
}
