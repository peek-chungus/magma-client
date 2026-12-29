package dev.pneumono.client.mixin;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import dev.pneumono.client.platform.Pipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PipelineCache.class)
abstract class PipelineCacheMixin {
	/** Waits if {@link Pipelines} is using the shaders that are about to go. */
	@Inject(method = "close", at = @At("HEAD"))
	private void pneumono$free(CallbackInfo info) {
		Pipelines.free((PipelineCache) (Object) this);
	}

	@Inject(method = "get(Lcom/mojang/blaze3d/pipeline/PipelineCache$Key;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/PipelineBuilder;compilePipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Subpass;Lcom/mojang/blaze3d/pipeline/ShaderSource;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline$Pending;"))
	private void pneumono$count(PipelineCache.Key key, CallbackInfoReturnable<CompiledRenderPipeline> info) {
		Pipelines.madeWhileDrawing(key.pipeline());
	}
}
