package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import dev.pneumono.client.LighterShaders;
import dev.pneumono.client.platform.Pipelines;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Mixin(ShaderManager.class)
abstract class ShaderManagerMixin {
	/** Also the shaders of Sodium. */
	@ModifyExpressionValue(method = {"loadShader", "loadInclude"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
	private static String pneumono$lighter(String shader) {
		return LighterShaders.lighter(shader);
	}

	@Inject(method = "compilePipelines", at = @At("HEAD"))
	private static void pneumono$read(PipelineBuilder builder, ShaderSource shaders, List<PipelineCache.Key> pipelines, Executor workers, Executor renderThread, CallbackInfoReturnable<CompletableFuture<List<CompiledRenderPipeline>>> info) {
		Pipelines.shadersRead(shaders);
	}

	/** The game does not wait for these threads when it closes. */
	@ModifyVariable(method = "compilePipelines", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static Executor pneumono$untilClosed(Executor workers) {
		return Pipelines.untilClosed(workers);
	}

	@Inject(method = "apply", at = @At("TAIL"))
	private void pneumono$inUse(CallbackInfo info, @Local(name = "pipelineCache") PipelineCache pipelines) {
		Pipelines.shadersInUse(pipelines);
	}

	/**
	 * When the game can't load an effect, it switches off all resource packs. That has to wait until it really needs the effect,
	 * which for glowing outlines may be never. Leaving here means that it tries again then.
	 */
	@Inject(method = "getPostChain", at = @At(value = "INVOKE", target = "Lorg/slf4j/Logger;error(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V", remap = false), cancellable = true)
	private void pneumono$notNeededYet(Identifier id, Set<Identifier> targets, CallbackInfoReturnable<PostChain> info) {
		if (Pipelines.loadingAhead()) info.setReturnValue(null);
	}
}
