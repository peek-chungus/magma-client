package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.DebugText;
import dev.pneumono.client.TickCache;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugGroupContents;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.ToIntFunction;

/** Measures the lines of the F3 screen once per tick, not in every frame. */
@Mixin(DebugGroupContents.class)
abstract class DebugLinesMixin {
	/** The lines without a name in front. */
	@ModifyArg(method = "extract", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;mapToInt(Ljava/util/function/ToIntFunction;)Ljava/util/stream/IntStream;", ordinal = 0), require = 0)
	private ToIntFunction<String> pneumono$widths(ToIntFunction<String> measure, @Local(argsOnly = true) Font font) {
		Operation<Integer> game = words -> measure.applyAsInt((String) words[1]);
		return line -> DebugText.width(font, line, game);
	}

	/** The names in front of the facts. */
	@WrapOperation(method = {"extract", "lambda$extract$0"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;width(Ljava/lang/String;)I"), require = 0)
	private static int pneumono$width(Font font, String name, Operation<Integer> measure) {
		return DebugText.width(font, name, measure);
	}

	/** The facts themselves, which stay the same objects until the next tick. */
	@WrapOperation(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;width(Lnet/minecraft/network/chat/FormattedText;)I"), require = 0)
	private int pneumono$width(Font font, FormattedText fact, Operation<Integer> measure) {
		Integer width = TickCache.get(TickCache.Kind.DEBUG, fact);
		if (width == null) TickCache.put(TickCache.Kind.DEBUG, fact, width = measure.call(font, fact));
		return width;
	}

	@WrapOperation(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"), require = 0)
	private void pneumono$draw(GuiGraphicsExtractor screen, Font font, String line, int x, int y, int color, boolean shadow, Operation<Void> draw) {
		FormattedCharSequence letters = DebugText.letters(line);
		if (letters == null) draw.call(screen, font, line, x, y, color, shadow);
		else screen.text(font, letters, x, y, color, shadow);
	}
}
