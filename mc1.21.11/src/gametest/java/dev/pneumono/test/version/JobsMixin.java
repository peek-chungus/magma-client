package dev.pneumono.test.version;

import dev.pneumono.test.Work;
import org.lwjgl.vulkan.VkQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Counts how often something is handed to the graphics card, whoever does it. */
@Pseudo
@Mixin(targets = "org.lwjgl.vulkan.VK10", remap = false)
abstract class JobsMixin {
	@Inject(method = "nvkQueueSubmit(Lorg/lwjgl/vulkan/VkQueue;IJJ)I", at = @At("HEAD"))
	private static void pneumono$count(VkQueue queue, int count, long jobs, long fence, CallbackInfoReturnable<Integer> info) {
		Work.jobs++;
	}
}
