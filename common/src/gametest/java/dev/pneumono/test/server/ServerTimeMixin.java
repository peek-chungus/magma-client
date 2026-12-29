package dev.pneumono.test.server;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The server loads chunks in the time left after each tick, and always gets at least one tick's worth of it. The test
 * framework uses that time up by making the server wait for the client's frame. With frames slower than 20 per second, no
 * chunk ever loaded and tests failed with "Timeout loading world". This starts the time after the wait instead.
 */
@Mixin(MinecraftServer.class)
abstract class ServerTimeMixin {
	private static final long TICK_NANOS = 50_000_000;

	@Shadow private long delayedTasksMaxNextTickTimeNanos;

	@Inject(method = "waitUntilNextTick", at = @At("HEAD"))
	private void pneumono$timeForChunks(CallbackInfo info) {
		delayedTasksMaxNextTickTimeNanos = Math.max(delayedTasksMaxNextTickTimeNanos, Util.getNanos() + TICK_NANOS);
	}
}
