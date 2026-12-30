package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.platform.Ground;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Works out the ground of one chunk, box by box. */
@Mixin(NoiseChunk.class)
abstract class NoiseChunkMixin implements Ground.Layers {
	@Shadow @Final List<NoiseChunk.NoiseInterpolator> interpolators;
	@Shadow @Final List<?> cellCaches;
	@Shadow @Final private Aquifer aquifer;
	@Shadow @Final private Blender blender;
	@Shadow @Final @Mutable private NoiseChunk.BlockStateFiller blockStateRule;
	@Shadow @Final int cellWidth;
	@Shadow @Final int cellHeight;
	@Shadow @Final int cellCountXZ;
	@Shadow @Final @Mutable int cellCountY;
	@Shadow @Final int cellNoiseMinY;
	@Shadow @Final private int firstCellX;
	@Shadow @Final private int firstCellZ;
	@Shadow private int cellStartBlockX;
	@Shadow int cellStartBlockY;
	@Shadow private int cellStartBlockZ;

	@Unique private @Nullable DensityFunction pneumono$veins;
	@Unique private @Nullable Ground pneumono$ground;
	@Unique private NoiseChunk.BlockStateFiller pneumono$game;
	/** The answer is the same for all blocks of the box. */
	@Unique private boolean pneumono$clear;

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/OreVeinifier;create(Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/PositionalRandomFactory;)Lnet/minecraft/world/level/levelgen/NoiseChunk$BlockStateFiller;"))
	private NoiseChunk.BlockStateFiller pneumono$rememberVeins(DensityFunction where, DensityFunction ridges, DensityFunction gaps, PositionalRandomFactory random, Operation<NoiseChunk.BlockStateFiller> game) {
		pneumono$veins = where;
		return game.call(where, ridges, gaps, random);
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void pneumono$leaveOutTheSky(CallbackInfo info) {
		pneumono$game = blockStateRule;
		if (cellCaches.size() != 1) return;
		DensityFunction rock = ((DensityFunctions.MarkerOrMarked) cellCaches.getFirst()).wrapped();
		pneumono$ground = Ground.of(rock, pneumono$veins, aquifer, !blender.isEmpty());
		if (pneumono$ground == null) return;
		cellCountY = pneumono$ground.layersWithoutSky(rock, firstCellX * cellWidth, firstCellZ * cellWidth, cellCountXZ * cellWidth, cellNoiseMinY, cellHeight, cellCountY);
		for (NoiseChunk.NoiseInterpolator corners : interpolators) ((Ground.Corners) corners).pneumono$makeRoom(cellCountY, cellCountXZ);
	}

	@Override
	public int pneumono$layers() {
		return cellCountY;
	}

	/** Outside of normal chunks, the game also asks for the layers in the sky, to find out where the ground starts. */
	@Inject(method = "selectCellYZ", at = @At("HEAD"), cancellable = true)
	private void pneumono$sky(int layer, int z, CallbackInfo info) {
		if (layer < cellCountY || pneumono$ground == null) return;
		cellStartBlockY = (layer + cellNoiseMinY) * cellHeight;
		cellStartBlockZ = (firstCellZ + z) * cellWidth;
		pneumono$clear = true;
		blockStateRule = pneumono$ground.air();
		info.cancel();
	}

	@WrapOperation(method = "selectCellYZ", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/DensityFunction;fillArray([DLnet/minecraft/world/level/levelgen/DensityFunction$ContextProvider;)V"))
	private void pneumono$lookAtTheBox(DensityFunction rock, double[] values, DensityFunction.ContextProvider blocks, Operation<Void> game) {
		NoiseChunk.BlockStateFiller answer = pneumono$ground == null ? null : pneumono$ground.look(cellStartBlockX, cellStartBlockY, cellStartBlockZ, cellWidth, cellHeight);
		pneumono$clear = answer != null;
		blockStateRule = pneumono$clear ? answer : pneumono$game;
		if (!pneumono$clear) game.call(rock, values, blocks);
	}

	/** A pack may mix numbers that are mixed themselves. There, the game takes the last ones from the boxes before. */
	@Inject(method = "advanceCellX", at = @At("HEAD"))
	private void pneumono$leaveTheLastNumbers(int x, CallbackInfo info) {
		if (!pneumono$clear) return;
		double last = (cellWidth - 1.0) / cellWidth;
		for (NoiseChunk.NoiseInterpolator corners : interpolators) ((Ground.Corners) corners).pneumono$mix(last, 0, last);
	}

	@ModifyExpressionValue(method = {"updateForY", "updateForX", "updateForZ"}, at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/levelgen/NoiseChunk;interpolators:Ljava/util/List;"))
	private List<NoiseChunk.NoiseInterpolator> pneumono$nothingToMix(List<NoiseChunk.NoiseInterpolator> game) {
		return pneumono$clear ? List.of() : game;
	}
}
