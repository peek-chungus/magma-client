package dev.pneumono.client.mixin;

import com.mojang.renderpearl.backend.vulkan.VulkanGpuTexture;
import dev.pneumono.client.platform.Traced;
import dev.pneumono.core.StepOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(VulkanGpuTexture.class)
abstract class VulkanGpuTextureMixin implements Traced {
	@Unique private StepOrder.Trace pneumono$trace;

	@Override
	public StepOrder.Trace pneumono$trace() {
		if (pneumono$trace == null) pneumono$trace = new StepOrder.Trace();
		return pneumono$trace;
	}
}
