package dev.pneumono.client.mixin.vulkan;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.pneumono.client.vulkan.VulkanPipelines;
import net.minecraft.client.renderer.PostPass;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Each time the game loads its resources, it makes blur and outlines again, with new pipelines. VulkanMod kept the ones from
 * before in memory until the game was closed.
 */
@Mixin(PostPass.class)
abstract class PostPassMixin {
	@Shadow @Final private RenderPipeline pipeline;

	@Inject(method = "close", at = @At("RETURN"))
	private void pneumono$freePipeline(CallbackInfo info) {
		VulkanPipelines.free(pipeline);
	}
}
