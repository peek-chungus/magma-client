package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.early.EarlyWorld;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.server.WorldLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Mixin(WorldOpenFlows.class)
abstract class WorldOpenFlowsMixin {
	@Inject(method = "openWorld", at = @At("HEAD"))
	private void pneumono$noNewWorld(CallbackInfo info) {
		EarlyWorld.openingSaved();
	}

	@WrapOperation(method = "loadWorldDataBlocking", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/WorldLoader;load(Lnet/minecraft/server/WorldLoader$InitConfig;Lnet/minecraft/server/WorldLoader$WorldDataSupplier;Lnet/minecraft/server/WorldLoader$ResultFactory;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
	private <D, R> CompletableFuture<R> pneumono$loadedBefore(WorldLoader.InitConfig config, WorldLoader.WorldDataSupplier<D> details, WorldLoader.ResultFactory<D, R> result,
			Executor background, Executor renderThread, Operation<CompletableFuture<R>> load) {
		return EarlyWorld.load(config, details, result, () -> load.call(config, details, result, background, renderThread));
	}
}
