package dev.pneumono.client.mixin;

import dev.pneumono.client.start.KeptClasses;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class CrashMixin {
	/** The game can also crash while it closes. */
	@Inject(method = "crash", at = @At("HEAD"))
	private static void pneumono$crashed(CallbackInfo info) {
		KeptClasses.crashed();
	}
}
