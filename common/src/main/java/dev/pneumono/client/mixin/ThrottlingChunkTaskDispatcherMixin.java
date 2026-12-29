package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.Modules;
import dev.pneumono.core.ChunkPace;
import net.minecraft.server.level.ThrottlingChunkTaskDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** This hands out the chunks around a player, nearest first, and only a few at a time. */
@Mixin(ThrottlingChunkTaskDispatcher.class)
abstract class ThrottlingChunkTaskDispatcherMixin {
	@ModifyExpressionValue(method = "popTasks", at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ThrottlingChunkTaskDispatcher;maxChunksInExecution:I"))
	private int pneumono$moreAtOnce(int game) {
		if (!Modules.FAST_WORLD_LOAD.on()) return game;
		var waiting = (ChunkTaskPriorityQueueAccess) ((ChunkTaskDispatcherAccess) this).pneumono$waiting();
		return ChunkPace.atOnce(game, waiting.pneumono$nearest());
	}
}
