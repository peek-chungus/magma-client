package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.WorldLoadTimer;
import dev.pneumono.client.early.EarlyWorld;
import dev.pneumono.client.early.PreparedData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.WorldLoader;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Mixin(CreateWorldScreen.class)
abstract class CreateWorldScreenMixin {
	@Shadow @Final private WorldCreationUiState uiState;

	@WrapWithCondition(method = "openCreateWorldScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/worldselection/CreateWorldScreen;queueLoadScreen(Lnet/minecraft/client/Minecraft;Lnet/minecraft/network/chat/Component;)V"))
	private static boolean pneumono$hasToLoad(Minecraft minecraft, Component message) {
		return !PreparedData.asking() && !EarlyWorld.screenIsReady();
	}

	/** To load the same data in advance, this method is called just to see which data that is. */
	@Inject(method = "openCreateWorldScreen", cancellable = true, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/WorldLoader;load(Lnet/minecraft/server/WorldLoader$InitConfig;Lnet/minecraft/server/WorldLoader$WorldDataSupplier;Lnet/minecraft/server/WorldLoader$ResultFactory;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
	private static void pneumono$onlyAsked(CallbackInfo info, @Local WorldLoader.InitConfig config) {
		if (PreparedData.answered(config)) info.cancel();
	}

	@WrapOperation(method = "openCreateWorldScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/WorldLoader;load(Lnet/minecraft/server/WorldLoader$InitConfig;Lnet/minecraft/server/WorldLoader$WorldDataSupplier;Lnet/minecraft/server/WorldLoader$ResultFactory;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
	private static <D, R> CompletableFuture<R> pneumono$loadedBefore(WorldLoader.InitConfig config, WorldLoader.WorldDataSupplier<D> details, WorldLoader.ResultFactory<D, R> result,
			Executor background, Executor renderThread, Operation<CompletableFuture<R>> load) {
		return EarlyWorld.load(config, details, result, () -> load.call(config, details, result, background, renderThread));
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void pneumono$opened(CallbackInfo info) {
		EarlyWorld.opened(uiState);
	}

	/** Runs every time the screen is shown, also after saying no to a warning. */
	@Inject(method = "repositionElements", at = @At("HEAD"))
	private void pneumono$notLoading(CallbackInfo info) {
		WorldLoadTimer.cancelled();
	}

	@Inject(method = "onCreate", at = @At("HEAD"))
	private void pneumono$clicked(CallbackInfo info) {
		WorldLoadTimer.clickedCreate();
	}

	@Inject(method = "createNewWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/worldselection/CreateWorldScreen;createNewWorldDirectory(Lnet/minecraft/client/Minecraft;Ljava/lang/String;Ljava/nio/file/Path;)Ljava/util/Optional;"))
	private void pneumono$pressed(CallbackInfoReturnable<Boolean> info) {
		EarlyWorld.pressedCreate(uiState);
	}

	/** A world for Realms is not made with createNewWorld, but uploaded. */
	@Inject(method = "createWorldAndCleanup", at = @At("RETURN"))
	private void pneumono$notNeeded(CallbackInfo info) {
		EarlyWorld.madeElsewhere();
	}

	@Inject(method = "popScreen", at = @At("HEAD"))
	private void pneumono$closed(CallbackInfo info) {
		EarlyWorld.closed();
	}
}
