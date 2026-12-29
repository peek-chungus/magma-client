package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.WideView;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.shader.Pipeline;
import net.vulkanmod.vulkan.shader.descriptor.UBO;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/** VulkanMod draws the land in pieces, and wrote down the camera, the fog and so on again for each piece. Now all pieces use the first one's. */
@Mixin(value = WorldRenderer.class, remap = false)
abstract class WorldRendererMixin {
	/** The values that the pieces share, while they get drawn. */
	@Unique private final List<UBO> pneumono$shared = new ArrayList<>();

	@WrapOperation(method = "renderSectionLayer", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/Renderer;uploadAndBindUBOs(Lnet/vulkanmod/vulkan/shader/Pipeline;)V"))
	private void pneumono$writeOnce(Renderer renderer, Pipeline pipeline, Operation<Void> bind) {
		bind.call(renderer, pipeline);
		if (!pneumono$shared.isEmpty() || !WideView.on()) return;
		for (UBO values : pipeline.getBuffers()) {
			if (!values.useGlobalBuffer()) continue;
			// This makes VulkanMod take them from where it last put them.
			values.setUseGlobalBuffer(false);
			pneumono$shared.add(values);
		}
	}

	@Inject(method = "renderSectionLayer", at = @At("RETURN"))
	private void pneumono$done(CallbackInfo info) {
		for (UBO values : pneumono$shared) values.setUseGlobalBuffer(true);
		pneumono$shared.clear();
	}
}
