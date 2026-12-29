package dev.pneumono.test.server;

import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ThrottlingChunkTaskDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DistanceManager.class)
public interface DistanceManagerAccess {
	@Accessor("ticketDispatcher") ThrottlingChunkTaskDispatcher pneumono$chunksForPlayers();
}
