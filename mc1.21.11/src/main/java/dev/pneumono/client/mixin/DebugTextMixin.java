package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.DebugText;
import dev.pneumono.client.hud.OtherTexts;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.UnaryOperator;

/** Puts the lines of the F3 screen together and measures them once per tick, not in every frame. */
@Mixin(DebugScreenOverlay.class)
abstract class DebugTextMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntry;display(Lnet/minecraft/client/gui/components/debug/DebugScreenDisplayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/chunk/LevelChunk;)V"), require = 0)
	private void pneumono$write(DebugScreenEntry entry, DebugScreenDisplayer screen, Level level, LevelChunk client, LevelChunk server, Operation<Void> ask) {
		DebugText.write(entry, screen, level, UnaryOperator.identity(), to -> ask.call(entry, to, level, client, server));
	}

	@WrapOperation(method = "renderLines", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;width(Ljava/lang/String;)I"), require = 0)
	private int pneumono$width(Font font, String line, Operation<Integer> measure) {
		return DebugText.width(font, line, measure);
	}

	/** Behind each line. Lines that the player keeps on the screen are there without F3 too, and the HUD makes room for them. */
	@WrapOperation(method = "renderLines", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"), require = 0)
	private void pneumono$place(GuiGraphics screen, int left, int top, int right, int bottom, int color, Operation<Void> draw, @Local(argsOnly = true) boolean onTheLeft) {
		draw.call(screen, left, top, right, bottom, color);
		OtherTexts.debugLine(onTheLeft, left, top, right, bottom);
	}

	@WrapOperation(method = "renderLines", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"), require = 0)
	private void pneumono$draw(GuiGraphics screen, Font font, String line, int x, int y, int color, boolean shadow, Operation<Void> draw) {
		FormattedCharSequence letters = DebugText.letters(line);
		if (letters == null) draw.call(screen, font, line, x, y, color, shadow);
		else screen.drawString(font, letters, x, y, color, shadow);
	}
}
