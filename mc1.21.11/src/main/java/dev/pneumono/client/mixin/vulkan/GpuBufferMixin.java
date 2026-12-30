package dev.pneumono.client.mixin.vulkan;

import com.mojang.blaze3d.buffers.GpuBuffer;
import dev.pneumono.client.vulkan.FrameNumbers;
import net.vulkanmod.render.engine.VkGpuBuffer;
import net.vulkanmod.vulkan.memory.buffer.Buffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/** Lets the graphics card read the numbers that are new in every frame where they were written, see {@link FrameNumbers}. */
@Mixin(value = VkGpuBuffer.class, remap = false)
abstract class GpuBufferMixin extends GpuBuffer implements FrameNumbers.Holder {
	@Shadow protected boolean closed;
	/** Whatever is drawn with this buffer asks for it anew. */
	@Shadow Buffer buffer;
	@Unique private FrameNumbers pneumono$numbers;

	private GpuBufferMixin(int usage, long size) {
		super(usage, size);
	}

	@Override
	public boolean pneumono$write(long start, ByteBuffer numbers) {
		if (pneumono$numbers == null) {
			if (!FrameNumbers.fit(this)) return false;
			pneumono$numbers = new FrameNumbers(buffer);
		}
		buffer = pneumono$numbers.write(start, numbers);
		return buffer != pneumono$numbers.own;
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void pneumono$free(CallbackInfo info) {
		if (closed || pneumono$numbers == null) return;
		pneumono$numbers.free();
		buffer = pneumono$numbers.own;
	}
}
