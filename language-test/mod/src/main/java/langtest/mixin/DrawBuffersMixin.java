package langtest.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import langtest.Saver;
import net.vulkanmod.render.chunk.buffer.DrawBuffers;
import net.vulkanmod.vulkan.memory.buffer.IndirectBuffer;
import net.vulkanmod.vulkan.memory.buffer.UniformBuffer;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DrawBuffers.class, remap = false)
abstract class DrawBuffersMixin implements Saver.Places {
	@Shadow @Final private UniformBuffer sectionDataBuffer;

	@Override
	public long langtest$places() {
		return sectionDataBuffer.getPointer();
	}

	@WrapOperation(method = "buildDrawBatchesIndirect", at = @At(value = "INVOKE",
			target = "Lorg/lwjgl/vulkan/VK10;vkCmdDrawIndexedIndirect(Lorg/lwjgl/vulkan/VkCommandBuffer;JJII)V"))
	private void langtest$count(VkCommandBuffer commands, long buffer, long offset, int count, int stride, Operation<Void> draw, @Local(argsOnly = true) IndirectBuffer list) {
		draw.call(commands, buffer, offset, count, stride);
		if (Saver.watching()) Saver.draws(list.getDataPtr() + offset, count, stride);
	}
}
