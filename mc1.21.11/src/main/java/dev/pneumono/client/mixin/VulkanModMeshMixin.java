package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** VulkanMod makes room for eight faces with every item layer, mostly for nothing. It grows by itself when faces are added. */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.chunk.build.frapi.mesh.MutableMeshImpl", remap = false)
abstract class VulkanModMeshMixin {
	@ModifyConstant(method = "<init>", constant = @Constant(intValue = 8), require = 0, remap = false)
	private static int pneumono$room(int faces) {
		return Modules.FAST_DRAWING.on() ? 1 : faces;
	}
}
