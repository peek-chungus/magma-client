package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderSource;
import dev.pneumono.client.PneumonoClient;
import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Fixes two things that VulkanMod 0.6.8 does when resource packs reload, which many servers cause when you join.
 * <p>
 * It keeps the source of every shader from the first load, so packs that change text or effects with shaders did nothing. Now it
 * reads them again. It cannot translate every shader, so one that fails is replaced by the last one that worked.
 * <p>
 * It also never freed the old pipelines, so every reload used up more memory.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.engine.VkGpuDevice", remap = false)
abstract class VulkanModShadersMixin {
	@Unique private final Map<Object, Object> pneumono$working = new HashMap<>();
	@Unique private final Map<Object, Object> pneumono$used = new HashMap<>();
	@Unique private Map<Object, Object> pneumono$sources;
	@Unique private boolean pneumono$fallBack;

	@Inject(method = "clearPipelineCache", at = @At("HEAD"), require = 0)
	private void pneumono$forgetSources(CallbackInfo info) {
		if (pneumono$sources != null && !PneumonoClient.BASELINE) pneumono$sources.clear();
	}

	@WrapOperation(method = "getCachedShaderSrc", at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"), require = 0)
	private Object pneumono$source(Map<Object, Object> sources, Object shader, Function<Object, Object> load, Operation<Object> cached) {
		pneumono$sources = sources;
		Object source = pneumono$fallBack ? pneumono$working.get(shader) : null;
		if (source == null) source = cached.call(sources, shader, load);
		pneumono$used.put(shader, source);
		return source;
	}

	@WrapOperation(method = "precompilePipeline", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/render/engine/VkGpuDevice;compilePipeline"), require = 0)
	private void pneumono$compile(@Coerce Object device, RenderPipeline pipeline, ShaderSource source, Operation<Void> compile) {
		pneumono$used.clear();
		try {
			compile.call(device, pipeline, source);
			pneumono$working.putAll(pneumono$used);
		} catch (RuntimeException e) {
			if (!pneumono$working.keySet().containsAll(pneumono$used.keySet())) throw e;
			PneumonoClient.LOGGER.warn("VulkanMod cannot use the resource pack's shader for {}, so the last one that worked stays: {}", pipeline.getLocation(), e.getMessage());
			pneumono$fallBack = true;
			try {
				compile.call(device, pipeline, source);
			} finally {
				pneumono$fallBack = false;
			}
		}
	}

	@WrapOperation(method = "compilePipeline*", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/interfaces/shader/ExtendedRenderPipeline;setPipeline"), require = 0)
	private void pneumono$freeOld(@Coerce Object pipeline, @Coerce Object compiled, Operation<Void> set) {
		Object old = PneumonoClient.BASELINE ? null : pneumono$call(pipeline, "getPipeline");
		set.call(pipeline, compiled);
		// VulkanMod waits until no frame uses it any more
		if (old != null && pneumono$replaceInBeryl(pipeline, compiled)) pneumono$call(old, "scheduleCleanUp");
	}

	/**
	 * Beryl draws the world with pipelines of its own, and after every frame it puts back the ones it remembers, so it must not
	 * remember an old one. Returns whether the old one can go.
	 */
	@Unique
	private static boolean pneumono$replaceInBeryl(Object pipeline, Object compiled) {
		if (!FabricLoader.getInstance().isModLoaded("beryl")) return true;
		try {
			Field remembered = pipeline.getClass().getDeclaredField("storedPipeline");
			remembered.setAccessible(true);
			if (remembered.get(pipeline) != null) remembered.set(pipeline, compiled);
			return true;
		} catch (ReflectiveOperationException e) {
			return false; // Another version, which may still need the old one.
		}
	}

	/** By name, because VulkanMod is not there when this compiles. */
	@Unique
	private static Object pneumono$call(Object target, String method) {
		try {
			return target.getClass().getMethod(method).invoke(target);
		} catch (ReflectiveOperationException e) {
			PneumonoClient.LOGGER.warn("VulkanMod changed, so old shaders stay in memory", e);
			return null;
		}
	}
}
