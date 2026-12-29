package dev.pneumono.client.mixin;

import net.minecraft.server.level.ChunkTaskDispatcher;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import net.minecraft.util.thread.TaskScheduler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkTaskDispatcher.class)
public interface ChunkTaskDispatcherAccess {
	@Accessor("queue") ChunkTaskPriorityQueue pneumono$waiting();

	@Accessor("executor") TaskScheduler<Runnable> pneumono$thread();
}
