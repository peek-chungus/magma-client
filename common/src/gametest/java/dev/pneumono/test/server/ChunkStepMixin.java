package dev.pneumono.test.server;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.test.BareGround;
import dev.pneumono.test.Grown;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.CompletableFuture;

@Mixin(ChunkStep.class)
abstract class ChunkStepMixin {
	@Shadow @Final private ChunkStatus targetStatus;

	/** First the last step before trees and so on, which the chunks next to it only get to see after this. Then the first step after which nothing is planted there any more. */
	@ModifyReturnValue(method = "apply", at = @At("RETURN"))
	private CompletableFuture<ChunkAccess> pneumono$look(CompletableFuture<ChunkAccess> making) {
		if (targetStatus == ChunkStatus.FEATURES.getParent()) return BareGround.made(making);
		return targetStatus == ChunkStatus.LIGHT ? Grown.made(making) : making;
	}
}
