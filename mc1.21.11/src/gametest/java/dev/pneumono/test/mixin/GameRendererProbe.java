package dev.pneumono.test.mixin;

import dev.pneumono.test.LateHud;
import dev.pneumono.test.MouseAge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererProbe {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final GuiRenderState guiRenderState;

	@Inject(method = "render", at = @At("HEAD"))
	private void pneumono$draw(CallbackInfo info) {
		MouseAge.onDraw();
	}

	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
	private void pneumono$late(CallbackInfo info) {
		if (LateHud.on) new GuiGraphics(minecraft, guiRenderState, 0, 0).fill(40, 40, 72, 72, LateHud.COLOR);
	}
}
