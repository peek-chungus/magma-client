package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.Modules;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The light of a chunk starts with a look at its blocks. From then on it has to hear about everything that still grows there from the
 * next chunk. But the game only marks the light as started once the light thread has got around to it, and what grows in between
 * is never told: a tree there casts no shade. With several threads that plant, it would happen more often than in the game.
 */
@Mixin(ProtoChunk.class)
abstract class ProtoChunkMixin {
	@Shadow private volatile @Nullable LevelLightEngine lightEngine;

	@ModifyExpressionValue(method = "setBlockState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/status/ChunkStatus;isOrAfter(Lnet/minecraft/world/level/chunk/status/ChunkStatus;)Z"))
	private boolean pneumono$lightHasStarted(boolean marked) {
		return marked || lightEngine != null && Modules.FAST_WORLD_LOAD.on();
	}
}
