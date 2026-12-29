package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.pneumono.client.WideView;
import dev.pneumono.client.platform.SodiumView;
import dev.pneumono.core.KeptView.Step;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/**
 * While you move or turn, Sodium 0.9.4 makes its list of what to draw again for every single frame, and has another thread search all loaded
 * parts of the world each time. Now both are for a slightly wider view, and are kept until you have moved or turned far enough. When you
 * stand still, Sodium does the same as always.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
abstract class SodiumSearchMixin {
	@Unique private static final String pneumono$SETUP = "setupTerrain(Lnet/minecraft/client/Camera;Lnet/caffeinemc/mods/sodium/client/render/viewport/Viewport;"
			+ "Lnet/caffeinemc/mods/sodium/client/util/FogParameters;ZZLorg/joml/Matrix4f;)V";
	@Unique private static final int pneumono$CULLING = 1 << 31;

	@Unique private final Matrix4f pneumono$matrix = new Matrix4f();
	@Unique private Object pneumono$view;
	@Unique private boolean pneumono$odd;

	@WrapMethod(method = pneumono$SETUP, require = 0)
	private void pneumono$widen(Camera camera, @Coerce Object view, @Coerce Object fog, boolean culling, boolean atOnce, Matrix4f matrix, Operation<Void> setup) {
		Frustum frustum = camera.getCullFrustum();
		boolean renew;
		if (SodiumView.ready() && WideView.on() && !atOnce && matrix == ((FrustumAccessor) frustum).pneumono$matrix()) {
			Step step = WideView.step(frustum, Float.floatToRawIntBits(SodiumView.fogEnd(fog)) | (culling ? pneumono$CULLING : 0), false);
			renew = step != Step.KEEP;
			if (renew) SodiumView.wide = step == Step.WIDE;
			if (step == Step.WIDE) {
				pneumono$view = SodiumView.viewport(WideView.around(frustum));
				SodiumView.started = false;
			}
			if (SodiumView.wide) view = pneumono$view;
			SodiumView.keep = !renew;
		} else {
			renew = WideView.forget();
			SodiumView.keep = SodiumView.wide = false;
		}
		// Sodium only uses this to see whether it is still the same as in the last frame, and makes a new list if not.
		if (renew) pneumono$odd = !pneumono$odd;
		if (pneumono$odd) matrix = pneumono$matrix.set(matrix).m33(matrix.m33() + 1);
		setup.call(camera, view, fog, culling, atOnce, matrix);
	}

	@WrapWithCondition(method = pneumono$SETUP, at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;notifyChangedCamera()V"), require = 0)
	private boolean pneumono$mayRenew(@Coerce Object lists) {
		SodiumView.hooks |= SodiumView.SKIPS_LIST;
		return !SodiumView.keep;
	}
}
