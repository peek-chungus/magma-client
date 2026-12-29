package dev.pneumono.test.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.pneumono.test.Work;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fabric works out the faces of a block here. For the ground, other threads do that. */
@Mixin(targets = "net.fabricmc.fabric.impl.client.renderer.VanillaBlockModelPartEncoder", remap = false)
abstract class BlockProbe {
	@Inject(method = "emitQuads", at = @At("HEAD"))
	private static void pneumono$count(CallbackInfo info) {
		if (RenderSystem.isOnRenderThread()) Work.blocks++;
	}
}
