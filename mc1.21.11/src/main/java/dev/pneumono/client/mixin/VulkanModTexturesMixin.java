package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.PneumonoClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Set;

/**
 * Fixes a crash in VulkanMod 0.6.8. At the start of a frame it forgets which textures a pipeline had bound, but only for pipelines
 * that drew in the frame before. One that paused can go on using a texture that is gone by now: the menu blur kept the picture of the
 * old window size, and opening a menu crashed the game. Never emptying the list makes it forget them for every pipeline.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.Renderer", remap = false)
abstract class VulkanModTexturesMixin {
	@WrapOperation(method = "resetDescriptors", at = @At(value = "INVOKE", target = "Ljava/util/Set;clear()V"), require = 0)
	private void pneumono$keepPipelines(Set<?> pipelines, Operation<Void> clear) {
		if (PneumonoClient.BASELINE) clear.call(pipelines);
	}
}
