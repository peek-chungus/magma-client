package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.hud.OtherTexts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugColumn;
import net.minecraft.client.renderer.Rect2i;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Lines of the F3 screen that the player keeps on the screen are there without F3 too, and the HUD makes room for them. */
@Mixin(DebugColumn.class)
abstract class DebugColumnMixin {
	@Shadow @Final private DebugColumn.Side side;

	/** The screen has its own size of text, so its width says how big its units are. */
	@ModifyExpressionValue(method = "add", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/debug/DebugGroupContents;extract(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/client/gui/Font;Lnet/minecraft/client/gui/components/debug/DebugColumn$Side;I)Lnet/minecraft/client/renderer/Rect2i;"), require = 0)
	private Rect2i pneumono$place(Rect2i lines, @Local(argsOnly = true) GuiGraphicsExtractor graphics, @Local(argsOnly = true) int width) {
		float unit = (float) graphics.guiWidth() / width;
		OtherTexts.debugLine(side == DebugColumn.Side.LEFT, (lines.getX() - 1) * unit, (lines.getY() - 1) * unit,
				(lines.getX() + lines.getWidth() + 1) * unit, (lines.getY() + lines.getHeight() + 1) * unit);
		return lines;
	}
}
