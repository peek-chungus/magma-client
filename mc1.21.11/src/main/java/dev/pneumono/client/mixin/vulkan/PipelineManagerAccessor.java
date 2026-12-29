package dev.pneumono.client.mixin.vulkan;

import net.vulkanmod.render.shader.PipelineManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = PipelineManager.class, remap = false)
public interface PipelineManagerAccessor {
	/** Makes the four that VulkanMod draws blocks and clouds with again. */
	@Invoker("createBasicPipelines")
	static void pneumono$createAll() {
		throw new AssertionError();
	}
}
