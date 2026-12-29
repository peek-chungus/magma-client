package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Frames;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.WorldLoadTimer;
import dev.pneumono.client.ZoomState;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow @Final public GameRenderer gameRenderer;
	@Shadow public LocalPlayer player;
	@Shadow private IntegratedServer singleplayerServer;

	@Inject(method = "runTick", at = @At("HEAD"))
	private void pneumono$frame(boolean advanceGameTime, CallbackInfo info) {
		Frames.onFrame();
	}

	@Inject(method = "doWorldLoad", at = @At("HEAD"))
	private void pneumono$worldLoad(CallbackInfo info) {
		WorldLoadTimer.serverStarting();
	}

	/** New worlds keep the loading screen up for an extra 500 ms after they are ready. */
	@ModifyExpressionValue(method = "doWorldLoad", at = @At(value = "CONSTANT", args = "longValue=500"))
	private long pneumono$noCloseDelay(long delay) {
		return Modules.FAST_WORLD_LOAD.on() ? 0 : delay;
	}

	/** The first two keys read are the ones that save and load a creative hotbar. Saving is on C too, the same key as zoom. */
	@WrapOperation(method = "handleKeybinds", at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z", ordinal = 0),
			@At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z", ordinal = 1)})
	private boolean pneumono$keepSavedHotbars(KeyMapping key, Operation<Boolean> isDown) {
		return isDown.call(key) && !ZoomState.uses(key);
	}

	@Inject(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;setSelectedSlot(I)V"))
	private void pneumono$slotPicked(CallbackInfo info) {
		ZoomState.slotPicked((Minecraft) (Object) this);
	}

	/**
	 * A world's server stops when it hears that the player has left. Whoever closes the window while the world is loading was never
	 * in, so there was nothing to hear, and the game waited for its server forever. Newer versions of the game tell it to stop.
	 */
	@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
	private void pneumono$stopServer(CallbackInfo info) {
		IntegratedServer server = singleplayerServer;
		if (server != null && player == null && !server.isStopped() && !PneumonoClient.BASELINE) server.execute(() -> server.halt(false));
	}

	/**
	 * The game makes the camera forget the world first, but then draws one more frame while leaving, and the camera takes hold of
	 * it again. The whole old world stayed in memory until the next one had opened.
	 */
	@Inject(method = {"disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", "clearClientLevel"}, at = @At("TAIL"))
	private void pneumono$letWorldGo(CallbackInfo info) {
		if (!PneumonoClient.BASELINE) gameRenderer.getMainCamera().reset();
	}
}
