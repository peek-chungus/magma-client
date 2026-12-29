package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.pneumono.client.PneumonoClient;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Queue;

/**
 * Fixes a rare freeze in VulkanMod 0.6.8. A thread that builds terrain looks for work and goes to sleep when there is none. A signal
 * that came between the two was lost. If it said "stop", the game waited for that thread forever, for example while leaving a world
 * or going to the Nether. If it said "new work", the last changed block could stay undrawn until something else changed. Now the
 * thread looks once more just before it sleeps, while nobody can send a signal.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.chunk.build.task.TaskDispatcher", remap = false)
abstract class VulkanModTerrainThreadsMixin {
	@Shadow
	private volatile boolean stopThreads;
	@Shadow
	@Final
	private Queue<?> highPriorityTasks;
	@Shadow
	@Final
	private Queue<?> lowPriorityTasks;

	@WrapWithCondition(method = "runTaskThread", at = @At(value = "INVOKE", target = "Ljava/lang/Object;wait()V"), require = 0)
	private boolean pneumono$nothingToDo(Object dispatcher) {
		return PneumonoClient.BASELINE || !stopThreads && highPriorityTasks.isEmpty() && lowPriorityTasks.isEmpty();
	}
}
