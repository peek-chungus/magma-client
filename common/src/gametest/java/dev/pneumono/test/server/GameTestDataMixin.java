package dev.pneumono.test.server;

import net.fabricmc.fabric.impl.gametest.FabricGameTestModInitializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fabric's tool for tests of another kind, which we don't have, adds them to the world data while it loads.
 * It mixes up two loads that run at the same time, which early worlds do, and one of them fails. The packs don't have this tool.
 */
@Mixin(value = FabricGameTestModInitializer.class, remap = false)
abstract class GameTestDataMixin {
	@Inject(method = "registerDynamicEntries", at = @At("HEAD"), cancellable = true)
	private static void pneumono$nothingToAdd(CallbackInfo info) {
		info.cancel();
	}
}
