package dev.pneumono.client.mixin.vulkan;

import dev.pneumono.client.Modules;
import dev.pneumono.client.vulkan.DrawLists;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.vulkanmod.render.chunk.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WorldRenderer.class, remap = false)
abstract class WorldRendererMixin {
	@Shadow private ClientLevel level;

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
}
