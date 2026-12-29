package dev.pneumono.client.mixin;

import com.mojang.blaze3d.platform.Window;
import dev.pneumono.client.KeptHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.GameRenderer;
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
	@Shadow @Final GuiRenderState guiRenderState;

	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/state/GuiRenderState;reset()V"))
	private void pneumono$start(DeltaTracker delta, boolean advance, CallbackInfo info) {
		Window window = minecraft.getWindow();
		// The spyglass opens a little further with each new HUD.
		boolean plain = advance && minecraft.level != null && minecraft.screen == null && minecraft.getOverlay() == null
				&& minecraft.isGameLoadFinished() && (minecraft.player == null || !minecraft.player.isScoping());
		if (KeptHud.start((KeptHud.Drawer) guiRenderer, plain, window.getWidth(), window.getHeight(), window.getGuiScale())) {
			((HudStateAccessor) guiRenderState).pneumono$setLast(null);
		}
	}
}
