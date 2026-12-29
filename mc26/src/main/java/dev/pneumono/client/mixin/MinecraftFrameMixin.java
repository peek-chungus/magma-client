package dev.pneumono.client.mixin;

import com.mojang.blaze3d.platform.SDLEventHandler;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.pneumono.client.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftFrameMixin {
	@Shadow @Final public MouseHandler mouseHandler;
	@Shadow @Final private SDLEventHandler sdlEventHandler;

	/** The game has just waited for a free screen image, which takes up to a whole screen refresh with VSync. */
	@Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/DeltaTracker$Timer;advanceRealTime(J)V"))
	private void pneumono$newestMouse(boolean advanceGameTime, CallbackInfo info) {
		if (!advanceGameTime || !Modules.LOW_LATENCY.shouldReadMouse()) return;
		RenderSystem.pollEvents(sdlEventHandler);
		mouseHandler.handleAccumulatedMovement();
	}
}
