package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.pneumono.client.KeptHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.WindowRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Leaves out working out the HUD in frames that show the last one again, see {@link KeptHud}. */
@Mixin(GameRenderer.class)
abstract class KeptHudMixin {
	@Shadow @Final private GuiRenderer guiRenderer;
	@Shadow @Final private GameRenderState gameRenderState;

	@WrapWithCondition(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V"))
	private boolean pneumono$hud(Gui gui, DeltaTracker delta, boolean inWorld, boolean loaded) {
		WindowRenderState window = gameRenderState.windowRenderState;
		boolean plain = inWorld && loaded && gui.screen() == null && gui.overlay() == null;
		boolean again = KeptHud.start((KeptHud.Drawer) guiRenderer, plain, window.width, window.height, window.guiScale);
		if (again) ((HudStateAccessor) gameRenderState.guiRenderState).pneumono$setLast(null);
		return !again;
	}
}
