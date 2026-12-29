package dev.pneumono.client.mixin;

import dev.pneumono.client.KeptHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.WindowRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Decides whether this frame shows the last HUD again, see {@link KeptHud}. */
@Mixin(GameRenderer.class)
abstract class KeptHudMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private GuiRenderer guiRenderer;
	@Shadow @Final private GameRenderState gameRenderState;

	@Inject(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V"))
	private void pneumono$start(DeltaTracker delta, boolean advance, CallbackInfo info) {
		WindowRenderState window = gameRenderState.windowRenderState;
		boolean plain = gameRenderState.shouldRenderLevel && minecraft.gui.screen() == null && minecraft.gui.overlay() == null;
		if (KeptHud.start((KeptHud.Drawer) guiRenderer, plain, window.width, window.height, window.guiScale)) {
			((HudStateAccessor) gameRenderState.guiRenderState).pneumono$setLast(null);
		}
	}
}
