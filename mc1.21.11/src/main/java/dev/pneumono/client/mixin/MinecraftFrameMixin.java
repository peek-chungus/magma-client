package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.InputDelay;
import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.FrameLimiter;
import dev.pneumono.client.platform.FrameQueue;
import dev.pneumono.client.platform.NewestMouse;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftFrameMixin {
	@Inject(method = "run", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V"))
	private void pneumono$waitForScreen(CallbackInfo info) {
		// There may be newer input by now, and this is still between two frames
		if (InputDelay.beforeFrame()) RenderSystemAccessor.pneumono$pollEvents();
	}

	@Inject(method = "runTick", at = @At("HEAD"))
	private void pneumono$waitForGraphicsCard(boolean advanceGameTime, CallbackInfo info) {
		FrameQueue.beforeFrame();
	}

	/** Waiting for the graphics card and running a tick both happen after the game read the mouse. */
	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;handleAccumulatedMovement()V"))
	private void pneumono$newestMouse(boolean advanceGameTime, CallbackInfo info) {
		if (!advanceGameTime || !Modules.LOW_LATENCY.on()) return;
		boolean playing = Modules.LOW_LATENCY.shouldReadMouse();
		InputDelay.beforeMouse(playing);
		if (playing) NewestMouse.read();
	}

	@WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;limitDisplayFPS(I)V"))
	private void pneumono$evenFrames(int fps, Operation<Void> limit) {
		long start = System.nanoTime();
		if (Modules.SMOOTH_MOTION.on() || InputDelay.planning()) FrameLimiter.limit(fps);
		else limit.call(fps);
		InputDelay.limited(System.nanoTime() - start);
	}

	@Inject(method = "runTick", at = @At("RETURN"))
	private void pneumono$frameSent(boolean advanceGameTime, CallbackInfo info) {
		FrameQueue.afterFrame();
	}
}
