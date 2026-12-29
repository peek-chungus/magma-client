package dev.pneumono.client.mixin;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where the last thing was put on the HUD. Without it, one can tell whether anything came afterwards. */
@Mixin(GuiRenderState.class)
interface HudStateAccessor {
	@Accessor("lastElementBounds")
	ScreenRectangle pneumono$last();

	@Accessor("lastElementBounds")
	void pneumono$setLast(ScreenRectangle place);
}
