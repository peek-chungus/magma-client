package dev.pneumono.client.mixin.vulkan;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import dev.pneumono.client.vulkan.FrameNumbers;
import net.vulkanmod.render.engine.VkCommandEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/** See {@link FrameNumbers}. */
@Mixin(value = VkCommandEncoder.class, remap = false)
abstract class CommandEncoderMixin {
	/** After VulkanMod has checked that everything is right, and before it starts a list of what to copy. */
	@Inject(method = "writeToBuffer", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/Renderer;getTransferCb()Lnet/vulkanmod/vulkan/queue/CommandPool$CommandBuffer;"), cancellable = true)
	private void pneumono$noCopy(GpuBufferSlice place, ByteBuffer numbers, CallbackInfo info) {
		if (((FrameNumbers.Holder) place.buffer()).pneumono$write(place.offset(), numbers)) info.cancel();
	}
}
