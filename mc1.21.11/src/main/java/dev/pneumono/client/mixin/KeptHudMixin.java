package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.platform.Window;
import dev.pneumono.client.KeptHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves out working out the HUD in frames that show the last one again, see {@link KeptHud}. */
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

	@WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"))
	private boolean pneumono$hud(Gui gui, GuiGraphics graphics, DeltaTracker delta) {
		return !KeptHud.again();
	}

	@WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderSavingIndicator(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"))
	private boolean pneumono$saving(Gui gui, GuiGraphics graphics, DeltaTracker delta) {
		return !KeptHud.again();
	}

	@WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/toasts/ToastManager;render(Lnet/minecraft/client/gui/GuiGraphics;)V"))
	private boolean pneumono$messages(ToastManager toasts, GuiGraphics graphics) {
		return !KeptHud.again();
	}

	@WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderDebugOverlay(Lnet/minecraft/client/gui/GuiGraphics;)V"))
	private boolean pneumono$debug(Gui gui, GuiGraphics graphics) {
		return !KeptHud.again();
	}
}
