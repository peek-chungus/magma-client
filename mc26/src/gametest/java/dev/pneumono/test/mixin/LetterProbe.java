package dev.pneumono.test.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.test.Work;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.font.glyphs.BakedSheetGlyph$GlyphInstance")
abstract class LetterProbe {
	@Unique private static Matrix4fc pneumono$last;

	@Inject(method = "render", at = @At("HEAD"))
	private void pneumono$count(Matrix4fc matrix, VertexConsumer to, int light, boolean flat, CallbackInfo info) {
		if (matrix != pneumono$last) Work.matrices++;
		pneumono$last = matrix;
	}
}
