package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.pneumono.client.start.SupportedFaces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skips the loop over all sides and support types if {@link SupportedFaces} knows the answers for this shape. */
@Mixin(targets = "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase$Cache")
abstract class BlockStateCacheMixin {
	@Unique private static final Direction[] NO_SIDES = {};
	@Shadow @Final @Mutable private boolean[] faceSturdy;

	@ModifyExpressionValue(method = "<init>", at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC, ordinal = 1,
			target = "Lnet/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase$Cache;DIRECTIONS:[Lnet/minecraft/core/Direction;"))
	private Direction[] pneumono$sides(Direction[] all, @Local(argsOnly = true) BlockState state, @Share("shape") LocalRef<VoxelShape> shape) {
		if (!SupportedFaces.on()) return all;
		VoxelShape support = state.getBlockSupportShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		boolean[] known = SupportedFaces.find(support);
		if (known == null) {
			shape.set(support);
			return all;
		}
		faceSturdy = known;
		return NO_SIDES;
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void pneumono$remember(CallbackInfo info, @Share("shape") LocalRef<VoxelShape> shape) {
		if (shape.get() != null) SupportedFaces.remember(shape.get(), faceSturdy);
	}
}
