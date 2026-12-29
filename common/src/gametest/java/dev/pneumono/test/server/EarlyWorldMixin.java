package dev.pneumono.test.server;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.early.EarlyWorld;
import dev.pneumono.test.EarlyWorlds;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/** The test API allows one server at a time and moves it and the client along in step. This makes early worlds follow that. */
@Mixin(value = EarlyWorld.class, remap = false)
abstract class EarlyWorldMixin {
	/** The test API opens these screens for its own servers too. */
	@Inject(method = {"prepare", "opened"}, at = @At("HEAD"), cancellable = true)
	private static void pneumono$onlyWhenAsked(CallbackInfo info) {
		if (!EarlyWorlds.allowed()) info.cancel();
	}

	/** The server waits for the client between its ticks here, so it could never stop while the client waits for it. */
	@WrapOperation(method = "stopLast", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;managedBlock(Ljava/util/function/BooleanSupplier;)V", remap = true))
	private static void pneumono$keepMoving(Minecraft minecraft, BooleanSupplier stopped, Operation<Void> original) {
		while (!stopped.getAsBoolean()) EarlyWorlds.nextPhases(minecraft);
	}
}
