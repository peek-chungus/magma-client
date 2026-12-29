package dev.pneumono.client.mixin.vulkan;

import dev.pneumono.client.vulkan.KeptDraws;
import net.vulkanmod.render.chunk.ChunkAreaManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChunkAreaManager.class, remap = false)
abstract class ChunkAreaManagerMixin {
	/** A search for what is in view starts, and empties the lists of what the last one found. */
	@Inject(method = "resetQueues", at = @At("HEAD"))
	private void pneumono$search(CallbackInfo info) {
		KeptDraws.search();
	}
}
