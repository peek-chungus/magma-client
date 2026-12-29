package dev.pneumono.client.mixin;

import dev.pneumono.client.PneumonoClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SystemToast.class)
abstract class SystemToastMixin {
	/**
	 * The thread that downloads resource packs takes its message away when it is done. If the game changed its list of messages at
	 * the same moment, that failed, and the pack counted as not downloaded. Servers that insist on their pack throw a player out then.
	 */
	@Inject(method = "forceHide(Lnet/minecraft/client/gui/components/toasts/ToastManager;Lnet/minecraft/client/gui/components/toasts/SystemToast$SystemToastId;)V", at = @At("HEAD"), cancellable = true)
	private static void pneumono$onMainThread(ToastManager messages, SystemToast.SystemToastId which, CallbackInfo info) {
		Minecraft game = Minecraft.getInstance();
		if (game.isSameThread() || PneumonoClient.BASELINE) return;
		info.cancel();
		game.execute(() -> SystemToast.forceHide(messages, which));
	}
}
