package dev.pneumono.test.version;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.pneumono.test.Frames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/**
 * VulkanMod starts its list of what to draw over each time it draws the world, but the graphics card only reads the list at the end of
 * the frame. The game draws the world once per frame, so that is fine. A test that draws it many times ({@link Frames}) had the card read
 * the last list, or old memory after its end, for all of them, and now and then that crashed. Here the list goes on until the frame is done.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.chunk.WorldRenderer", remap = false)
abstract class DrawListsMixin {
	@WrapWithCondition(method = "setupRenderer", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/memory/buffer/IndirectBuffer;reset()V"))
	private boolean pneumono$oncePerFrame(@Coerce Object list) {
		boolean first = Frames.isNew;
		Frames.isNew = false;
		return first;
	}
}
