package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.PneumonoClient;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fixes water that is nearly black under ice in VulkanMod 0.6.8. The game never uses smooth lighting for water, but VulkanMod does.
 * Smooth lighting darkens everything next to a full block like a dark corner. That is meant for stone at the shore. Light passes
 * through ice, slime, honey and leaves though, and the water right behind them can be seen.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.chunk.build.renderer.FluidRenderer", remap = false)
abstract class VulkanModWaterMixin {
	@Unique private static final float[] pneumono$BRIGHT = {1, 1, 1, 1};
	@Unique private final BlockState[] pneumono$around = new BlockState[6];
	@Unique private boolean pneumono$behindFullBlock;

	/** VulkanMod asks for all six before it draws any side. */
	@ModifyReturnValue(method = "getAdjBlockState", at = @At("RETURN"), require = 0)
	private BlockState pneumono$lookAround(BlockState state, @Local(argsOnly = true) Direction side) {
		pneumono$around[side.ordinal()] = state;
		return state;
	}

	@Inject(method = "updateQuad", at = @At("HEAD"), require = 0)
	private void pneumono$startSide(CallbackInfo info, @Local(argsOnly = true) Direction side) {
		BlockState next = pneumono$around[side.ordinal()];
		pneumono$behindFullBlock = next != null && !PneumonoClient.BASELINE && next.getShadeBrightness(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 1;
	}

	/** One for each corner. */
	@ModifyExpressionValue(method = "updateColor", at = @At(value = "FIELD", target = "Lnet/vulkanmod/render/chunk/build/light/data/QuadLightData;br:[F"), require = 0)
	private float[] pneumono$notDark(float[] shades) {
		return pneumono$behindFullBlock ? pneumono$BRIGHT : shades;
	}
}
