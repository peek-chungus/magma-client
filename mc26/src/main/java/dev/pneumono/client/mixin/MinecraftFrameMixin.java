package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.SDLEventHandler;
import com.mojang.renderpearl.api.device.GpuSurface;
import dev.pneumono.client.InputDelay;
import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.Direct3DScreen;
import dev.pneumono.client.platform.FrameLimiter;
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

	@Shadow public abstract void invalidateSurfaceConfiguration();

	@Inject(method = "run", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;pollEvents(Lcom/mojang/blaze3d/platform/SDLEventHandler;)V"))
	private void pneumono$waitForScreen(CallbackInfo info) {
		if (Direct3DScreen.outdated()) invalidateSurfaceConfiguration();
		InputDelay.beforeFrame();
	}

	@WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuSurface;acquireNextTexture()V"))
	private void pneumono$waitForImage(GpuSurface window, Operation<Void> wait) {
		long start = System.nanoTime();
		wait.call(window);
		InputDelay.waited(start);
	}

	/** Running a tick, and waiting for a free image, both happen after the game read the mouse. */
	@Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/DeltaTracker$Timer;advanceRealTime(J)V"))
	private void pneumono$newestMouse(boolean advanceGameTime, CallbackInfo info) {
		if (!advanceGameTime || !Modules.LOW_LATENCY.on()) return;
		boolean playing = Modules.LOW_LATENCY.shouldReadMouse();
		InputDelay.beforeMouse(playing);
		if (!playing) return;
		NewestMouse.read(sdlEventHandler);
		mouseHandler.handleAccumulatedMovement();
	}

	@WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuSurface;present()V"))
	private void pneumono$show(GpuSurface window, Operation<Void> show) {
		long start = System.nanoTime();
		show.call(window);
		InputDelay.waited(start);
		InputDelay.handedOver();
	}

	@WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/FramerateLimiter;limitDisplayFPS(I)V"))
	private void pneumono$limit(int fps, Operation<Void> limit) {
		long start = System.nanoTime();
		if (InputDelay.planning()) FrameLimiter.limit(fps);
		else limit.call(fps);
		InputDelay.limited(System.nanoTime() - start);
	}
}
