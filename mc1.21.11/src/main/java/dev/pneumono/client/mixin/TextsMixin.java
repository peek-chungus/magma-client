package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.pneumono.client.Modules;
import dev.pneumono.client.Texts;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;

/** Looks up the letters of a text once, not in every frame. See {@link Texts}. */
@Mixin(Font.class)
abstract class TextsMixin {
	@WrapMethod(method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;", require = 0)
	private Font.PreparedText pneumono$keep(FormattedCharSequence letters, float x, float y, int color, boolean shadow, boolean empty, int background, Operation<Font.PreparedText> prepare) {
		if (!Modules.FAST_DRAWING.on() || !RenderSystem.isOnRenderThread()) return prepare.call(letters, x, y, color, shadow, empty, background);
		return Texts.get((Font) (Object) this, letters, x, y, color, shadow, empty, background, () -> prepare.call(letters, x, y, color, shadow, empty, background));
	}
}
