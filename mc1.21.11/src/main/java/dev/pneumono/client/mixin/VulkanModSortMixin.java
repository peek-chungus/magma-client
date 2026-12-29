package dev.pneumono.client.mixin;

import dev.pneumono.client.PneumonoClient;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fixes holes in glass, water and ice in VulkanMod 0.6.8. They are drawn from the farthest face to the nearest, so they are put in a
 * new order when the player has moved a bit. If blocks nearby had just changed, that order was still made from the old faces, but
 * came after the new ones and was used for them. Some were then drawn twice and others not at all, until the player moved on.
 * <p>
 * Now the new order waits until the new faces are there. All of this runs on the render thread.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.chunk.RenderSection", remap = false)
abstract class VulkanModSortMixin {
	@Unique private boolean pneumono$rebuilding;
	/** What to call when the new faces are there, or null. */
	@Unique private Object pneumono$builders;
	@Unique private Vector3d pneumono$camera;

	@Inject(method = "createCompileTask", at = @At("RETURN"), require = 0)
	private void pneumono$rebuild(CallbackInfoReturnable<?> info) {
		pneumono$rebuilding = info.getReturnValue() != null;
	}

	@Inject(method = "cancelTasks", at = @At("HEAD"), require = 0)
	private void pneumono$cancel(CallbackInfoReturnable<Boolean> info) {
		pneumono$rebuilding = false;
		pneumono$builders = null;
	}

	@Inject(method = "resortTransparency", at = @At("HEAD"), cancellable = true, require = 0)
	private void pneumono$wait(@Coerce Object builders, Vector3d camera, CallbackInfoReturnable<Boolean> info) {
		if (!pneumono$rebuilding || PneumonoClient.BASELINE) return;
		pneumono$builders = builders;
		pneumono$camera = camera;
		info.setReturnValue(false);
	}

	@Inject(method = "setCompiledSection", at = @At("RETURN"), require = 0)
	private void pneumono$rebuilt(CallbackInfo info) {
		pneumono$rebuilding = false;
		Object builders = pneumono$builders;
		if (builders == null) return;
		pneumono$builders = null;
		try {
			// By name, because VulkanMod is not there when this compiles.
			getClass().getMethod("resortTransparency", builders.getClass(), Vector3d.class).invoke(this, builders, pneumono$camera);
		} catch (ReflectiveOperationException e) {
			PneumonoClient.LOGGER.warn("VulkanMod changed, so glass and water may be drawn in the wrong order", e);
		}
	}
}
