package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.start.EarlyStart;
import net.minecraft.client.main.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

@Mixin(Main.class)
abstract class MainMixin {
	@Inject(method = "main", at = @At("HEAD"))
	private static void pneumono$begin(String[] args, CallbackInfo info) {
		EarlyStart.begin();
	}

	@WrapOperation(method = "main", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/datafix/DataFixers;optimize(Ljava/util/Set;)Ljava/util/concurrent/CompletableFuture;"))
	private static CompletableFuture<?> pneumono$dataFixer(Set<?> types, Operation<CompletableFuture<?>> normal) {
		return EarlyStart.setUpDataFixer(() -> normal.call(types));
	}

	@WrapOperation(method = "main", at = @At(value = "INVOKE", target = "Lnet/minecraft/CrashReport;preload()V"))
	private static void pneumono$crashReport(Operation<Void> normal) {
		EarlyStart.tryCrashReport(normal::call);
	}
}
