package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.start.EarlyStart;
import net.minecraft.client.main.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 1.21.11 has no such step. It loads each library when it needs it. */
@Mixin(Main.class)
abstract class MainLibrariesMixin {
	@WrapOperation(method = "main", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeLibrariesBootstrap;loadLibraries()V"))
	private static void pneumono$libraries(Operation<Void> normal) {
		EarlyStart.loadLibraries(normal::call);
	}
}
