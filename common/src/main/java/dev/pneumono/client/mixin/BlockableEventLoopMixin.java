package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.ReloadStep;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Queue;

@Mixin(BlockableEventLoop.class)
abstract class BlockableEventLoopMixin {
	/**
	 * A server that throws a player out while their game loads its resource pack left them on the loading screen for good, because
	 * steps of the loading were thrown away too. The shaders of 26.4.1 alone are about 80 steps, so there it happens most easily.
	 */
	@WrapOperation(method = "dropAllTasks", at = @At(value = "INVOKE", target = "Ljava/util/Queue;clear()V"))
	private void pneumono$keepLoading(Queue<Runnable> waiting, Operation<Void> clear) {
		if (PneumonoClient.BASELINE) clear.call(waiting);
		else waiting.removeIf(task -> !(task instanceof ReloadStep));
	}
}
