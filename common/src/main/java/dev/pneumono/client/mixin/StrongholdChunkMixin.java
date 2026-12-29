package dev.pneumono.client.mixin;

import dev.pneumono.client.early.Strongholds;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ConcentricRingsStructurePlacement.class)
abstract class StrongholdChunkMixin {
	/** The game asks this for every new chunk, and waits until it knows where all strongholds are. */
	@Inject(method = "isPlacementChunk", at = @At("HEAD"), cancellable = true)
	private void pneumono$noneNear(ChunkGeneratorStructureState world, int chunkX, int chunkZ, CallbackInfoReturnable<Boolean> info) {
		if (((Strongholds) world).pneumono$noneNear((ConcentricRingsStructurePlacement) (Object) this, chunkX, chunkZ)) info.setReturnValue(false);
	}
}
