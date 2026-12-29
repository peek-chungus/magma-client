package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Modules;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The game makes a new matrix for every letter on the screen in every frame, and only needs it while it writes that letter. */
@Mixin(GlyphRenderState.class)
abstract class LetterMixin {
	@Unique private static final Matrix4f pneumono$matrix = new Matrix4f();

	@WrapOperation(method = "buildVertices", at = @At(value = "NEW", target = "()Lorg/joml/Matrix4f;"), require = 0)
	private Matrix4f pneumono$reuse(Operation<Matrix4f> make) {
		return Modules.FAST_DRAWING.on() ? pneumono$matrix.identity() : make.call();
	}
}
