package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.client.platform.ClientScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Widgets ask here where the mouse is. The client's screens draw them at another size than the game's GUI. */
@Mixin(GuiGraphicsExtractor.class)
abstract class GuiGraphicsExtractorMixin {
	@ModifyReturnValue(method = {"mouseX", "mouseY"}, at = @At("RETURN"))
	private int pneumono$widgetMouse(int position) {
		return ClientScreen.widgetMouse(position);
	}
}
