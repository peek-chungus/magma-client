package dev.pneumono.client.mixin;

import dev.pneumono.client.WorldLoadTimer;
import dev.pneumono.client.early.EarlyWorld;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CreateWorldScreen.class)
abstract class CreateWorldScreenMixin {
	@Shadow @Final private WorldCreationUiState uiState;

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
