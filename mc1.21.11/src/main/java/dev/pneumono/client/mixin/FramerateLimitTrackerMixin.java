package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import dev.pneumono.client.Benchmark;
import dev.pneumono.client.Modules;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FramerateLimitTracker.class)
abstract class FramerateLimitTrackerMixin {
	@Shadow @Final private Minecraft minecraft;

	@ModifyReturnValue(method = "getFramerateLimit", at = @At("RETURN"))
	private int pneumono$limit(int limit) {
		if (Benchmark.running()) return Benchmark.NO_LIMIT;
		if (!Modules.BACKGROUND_FPS.on() || minecraft.isWindowActive()) return limit;
		return Math.min(limit, Modules.BACKGROUND_FPS.fps(minecraft.getConnection() != null && !minecraft.hasSingleplayerServer()));
	}
}
