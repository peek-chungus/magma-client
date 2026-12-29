package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.start.CompiledShaders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Asks for shaders that were translated before, see {@link CompiledShaders}. If all of them were, the translator isn't even loaded. */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.shader.GraphicsPipeline", remap = false)
abstract class VulkanModCompileMixin {
	@Coerce
	@WrapOperation(method = "createShaderModules", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/shader/SPIRVUtils;compileShader"), require = 0)
	private Object pneumono$translate(String name, String source, @Coerce Object kind, Operation<Object> translate) {
		return CompiledShaders.get(name, source, kind, () -> translate.call(name, source, kind));
	}
}
