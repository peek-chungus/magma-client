package dev.pneumono.client.mixin;

import net.minecraft.server.level.ChunkTaskPriorityQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkTaskPriorityQueue.class)
public interface ChunkTaskPriorityQueueAccess {
	/** How far the nearest chunk that waits is from a player, in chunks. */
	@Accessor("topPriorityQueueIndex") int pneumono$nearest();
}
