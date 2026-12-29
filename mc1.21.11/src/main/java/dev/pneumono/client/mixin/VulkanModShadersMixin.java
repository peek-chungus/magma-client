package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderSource;
import com.mojang.blaze3d.shaders.ShaderType;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.vulkan.PackShaders;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Fixes what VulkanMod 0.6.8 does with the shaders of resource packs, which come with many packs and servers.
 * <p>
 * It kept the source of every shader from the first load, so one from a pack that came later did nothing. Now it reads them again.
 * <p>
 * It understands less than a graphics driver does. When it gave up on one shader, the game switched off all resource packs, at
 * every start, or crashed if that one was for blur or outlines. Now {@link PackShaders} writes it in a simpler way, and if that does
 * not help, only this one shader is left out.
 * <p>
 * It never freed the old pipelines, so every reload used up more memory.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.engine.VkGpuDevice", remap = false)
abstract class VulkanModShadersMixin {
	/** Which way of getting at the shaders is tried right now, from the best to the last. */
	@Unique private static final int FROM_PACK = 0, SIMPLER = 1, WITHOUT_PACK = 2;
	@Unique private Map<Object, Object> pneumono$sources;
	@Unique private final Set<String> pneumono$handedOver = new HashSet<>();
	@Unique private int pneumono$way = FROM_PACK;
	@Unique private Exception pneumono$problem;

	@Inject(method = "clearPipelineCache", at = @At("HEAD"), require = 0)
	private void pneumono$forgetSources(CallbackInfo info) {
		if (pneumono$sources != null && !PneumonoClient.BASELINE) pneumono$sources.clear();
	}

	@WrapOperation(method = "getCachedShaderSrc", at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"), require = 0)
	private Object pneumono$source(Map<Object, Object> sources, Object key, Function<Object, Object> load, Operation<Object> cached, @Local(argsOnly = true) Identifier shader,
			@Local(argsOnly = true) ShaderType type, @Local(argsOnly = true) ShaderDefines defines, @Local(argsOnly = true) ShaderSource packs) {
		pneumono$sources = sources;
		String source = (String) cached.call(sources, key, load);
		if (PneumonoClient.BASELINE) return source;
		if (pneumono$way == WITHOUT_PACK) {
			// A few are always VulkanMod's own
			String own = Objects.equals(source, packs.get(shader, type)) ? PackShaders.own(shader, type) : null;
			return own == null ? source : own;
		}
		String items = PackShaders.items(shader, type, packs);
		if (items != null) source = items;
		return pneumono$way == SIMPLER ? PackShaders.simpler(source, type, defines, pneumono$handedOver) : source;
	}

	@WrapOperation(method = {"precompilePipeline", "compilePipeline*"}, at = @At(value = "INVOKE", target = "Lnet/vulkanmod/render/engine/VkGpuDevice;compilePipeline"), require = 0)
	private void pneumono$compile(@Coerce Object device, RenderPipeline pipeline, ShaderSource source, Operation<Void> compile) {
		try {
			compile.call(device, pipeline, source);
			return;
		} catch (RuntimeException e) {
			if (PneumonoClient.BASELINE) throw e;
		}
		try {
			pneumono$way = SIMPLER;
			pneumono$handedOver.clear();
			pneumono$problem = null;
			compile.call(device, pipeline, source);
		} catch (RuntimeException e) {
			String problem = String.valueOf((pneumono$problem == null ? e : pneumono$problem).getMessage()).strip().replaceAll("\\s+", " ");
			PneumonoClient.LOGGER.warn("VulkanMod cannot use the resource pack's shader for {}, so it is left out: {}", pipeline.getLocation(), problem);
			pneumono$way = WITHOUT_PACK;
			compile.call(device, pipeline, source);
		} finally {
			pneumono$way = FROM_PACK;
		}
	}

	/** Only here VulkanMod says what is wrong with a shader. It fills the log with it, also when another way works. */
	@WrapOperation(method = "compilePipeline*", at = @At(value = "INVOKE", target = "Ljava/lang/Exception;printStackTrace()V"), require = 0)
	private void pneumono$remember(Exception problem, Operation<Void> print) {
		if (PneumonoClient.BASELINE || pneumono$way == WITHOUT_PACK) print.call(problem);
		else pneumono$problem = problem;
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
