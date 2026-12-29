package dev.pneumono.test.server;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ThrottlingChunkTaskDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ThrottlingChunkTaskDispatcher.class)
public interface ThrottlingChunkTaskDispatcherAccess {
	@Accessor("chunkPositionsInExecution") LongSet pneumono$loading();
}
