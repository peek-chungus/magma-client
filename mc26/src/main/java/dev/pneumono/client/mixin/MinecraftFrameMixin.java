package dev.pneumono.client.mixin;

import com.mojang.blaze3d.platform.SDLEventHandler;
import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.NewestMouse;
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
		NewestMouse.read(sdlEventHandler);
		mouseHandler.handleAccumulatedMovement();
	}
}
