package dev.pneumono.test.server;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.test.BareGround;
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

	/** The last step before trees and so on. The chunks next to it only get to see it after this. */
	@ModifyReturnValue(method = "apply", at = @At("RETURN"))
	private CompletableFuture<ChunkAccess> pneumono$look(CompletableFuture<ChunkAccess> making) {
		return targetStatus == ChunkStatus.FEATURES.getParent() ? BareGround.made(making) : making;
	}
}
