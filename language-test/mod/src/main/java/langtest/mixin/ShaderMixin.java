package langtest.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import langtest.Saver;
import net.vulkanmod.vulkan.shader.GraphicsPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.ByteBuffer;

@Mixin(value = GraphicsPipeline.class, remap = false)
abstract class ShaderMixin {
	/** The programs for the graphics card, as the driver gets them: first the one for corners, then the one for pixels. */
	@WrapOperation(method = "createShaderModules", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/shader/GraphicsPipeline;createShaderModule(Ljava/nio/ByteBuffer;)J"))
	private long langtest$keep(ByteBuffer code, Operation<Long> create) {
		if (((GraphicsPipeline) (Object) this).name.equals("terrain")) Saver.shader(code);
		return create.call(code);
	}
}
