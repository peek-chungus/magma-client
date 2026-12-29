package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts the letters that the game writes one number at a time. */
@Mixin(BakedSheetGlyph.class)
abstract class LetterCornersProbe {
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;addVertex(Lorg/joml/Matrix4fc;FFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;", ordinal = 0))
	private void pneumono$count(CallbackInfo info) {
		Work.letters++;
	}
}
