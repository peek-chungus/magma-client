package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.client.Modules;
import dev.pneumono.core.SubTick;
import it.unimi.dsi.fastutil.floats.FloatUnaryOperator;
import net.minecraft.client.DeltaTracker;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DeltaTracker.Timer.class)
abstract class DeltaTrackerTimerMixin {
	@Shadow @Final private float msPerTick;
	@Shadow @Final private FloatUnaryOperator targetMsptProvider;
	@Shadow private boolean paused;
	@Shadow private boolean frozen;
	@Unique private float pneumono$lost;

	/** Runs right after the game read its clock, so the exact time read here belongs to the same moment. */
	@Inject(method = "advanceGameTime", at = @At("HEAD"))
	private void pneumono$exactTime(long millis, CallbackInfoReturnable<Integer> info) {
		pneumono$lost = Modules.SMOOTH_MOTION.on() ? SubTick.lost(Util.getNanos(), millis, targetMsptProvider.apply(msPerTick)) : 0;
	}

	@ModifyReturnValue(method = "getGameTimeDeltaPartialTick", at = @At("RETURN"))
	private float pneumono$smooth(float partialTick) {
		return paused || frozen || pneumono$lost == 0 ? partialTick : SubTick.add(partialTick, pneumono$lost);
	}
}
