package dev.pneumono.client.mixin;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import dev.pneumono.client.platform.Traced;
import dev.pneumono.core.StepOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(VulkanGpuBuffer.class)
abstract class VulkanGpuBufferMixin implements Traced.Buffer {
	@Unique private StepOrder.Trace pneumono$trace;
	@Unique private GpuBufferSlice pneumono$fresh;

	@Override
	public StepOrder.Trace pneumono$trace() {
		if (pneumono$trace == null) pneumono$trace = new StepOrder.Trace();
		return pneumono$trace;
	}

	@Override
	public GpuBufferSlice pneumono$fresh() {
		return pneumono$fresh;
	}

	@Override
	public void pneumono$fresh(GpuBufferSlice from) {
		pneumono$fresh = from;
	}
}
