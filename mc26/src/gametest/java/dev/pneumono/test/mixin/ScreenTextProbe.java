package dev.pneumono.test.mixin;

import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiTextRenderState.class)
public interface ScreenTextProbe {
	@Accessor
	FormattedCharSequence getText();

	@Accessor
	int getX();

	@Accessor
	int getY();

	@Accessor
	int getColor();
}
