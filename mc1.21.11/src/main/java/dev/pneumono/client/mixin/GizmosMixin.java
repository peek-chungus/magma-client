package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game gets ready to draw the shapes of its debug views in every frame, also when there are none. */
@Mixin(DrawableGizmoPrimitives.class)
abstract class GizmosMixin {
	@Shadow private boolean isEmpty;

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void pneumono$nothingToDraw(CallbackInfo info) {
		if (isEmpty && Modules.FAST_DRAWING.on()) info.cancel();
	}
}
