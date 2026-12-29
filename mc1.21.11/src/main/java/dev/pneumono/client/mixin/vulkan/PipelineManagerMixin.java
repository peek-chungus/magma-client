package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.vulkan.PackFog;
import net.vulkanmod.render.shader.PipelineManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PipelineManager.class, remap = false)
abstract class PipelineManagerMixin {
	@WrapOperation(method = "createPipeline*", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/render/shader/ShaderLoadUtil;loadShader(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"))
	private static String pneumono$packFog(String folder, String file, Operation<String> load, @Local(argsOnly = true, ordinal = 0) String name) {
		return PackFog.into(load.call(folder, file), name + file.substring(file.lastIndexOf('.')));
	}
}
