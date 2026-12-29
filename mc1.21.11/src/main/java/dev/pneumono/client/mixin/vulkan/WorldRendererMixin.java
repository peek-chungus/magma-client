package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Modules;
import dev.pneumono.client.WideView;
import dev.pneumono.client.vulkan.DrawLists;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.shader.Pipeline;
import net.vulkanmod.vulkan.shader.descriptor.UBO;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = WorldRenderer.class, remap = false)
abstract class WorldRendererMixin {
	@Shadow private ClientLevel level;
	/** The values that the pieces of land share, while they get drawn. */
	@Unique private final List<UBO> pneumono$shared = new ArrayList<>();

	/**
	 * With every respawn and every way into another world, VulkanMod made its grid for all the chunks in view twice. The first one
	 * was still for the world that you had just left, and was thrown away at once.
	 */
	@Inject(method = "allChanged", at = @At("HEAD"), cancellable = true)
	private void pneumono$notForTheLastWorld(CallbackInfo info) {
		ClientLevel now = Minecraft.getInstance().level;
		if (Modules.FEWER_FREEZES.on() && now != null && now != level) info.cancel();
	}

	@Inject(method = "allChanged", at = @At("RETURN"))
	private void pneumono$made(CallbackInfo info) {
		DrawLists.worldIsReady();
	}

	/** VulkanMod draws the land in pieces, and wrote down the camera, the fog and so on again for each piece. Now all pieces use the first one's. */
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
