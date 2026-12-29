package dev.pneumono.client.mixin;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(PipelineCache.class)
public interface PipelineCacheAccessor {
	@Accessor("cache")
	Map<PipelineCache.Key, CompiledRenderPipeline> pneumono$pipelines();

	@Accessor("shaderSource")
	ShaderSource pneumono$shaders();
}
