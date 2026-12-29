package dev.pneumono.test.mixin;

import dev.pneumono.test.Events;
import dev.pneumono.test.LateHud;
import dev.pneumono.test.MouseAge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererProbe {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private GameRenderState gameRenderState;

	@Inject(method = "update", at = @At("HEAD"))
	private void pneumono$draw(CallbackInfo info) {
		MouseAge.onDraw();
		Events.drawing();
	}

	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
	private void pneumono$late(CallbackInfo info) {
		if (LateHud.place == LateHud.Place.BEFORE_DRAWING) new GuiGraphicsExtractor(minecraft, gameRenderState.guiRenderState, 0, 0).fill(40, 40, 72, 72, LateHud.COLOR);
	}
}
