package bench.mixin;

import bench.Script;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldOptions.class)
abstract class WorldOptionsMixin {
	/** Stands in for the random seed of a player who does not type one, so that every setup makes the same world. */
	@Inject(method = "defaultWithRandomSeed", at = @At("HEAD"), cancellable = true)
	private static void bench$seed(CallbackInfoReturnable<WorldOptions> info) {
		info.setReturnValue(new WorldOptions(Script.seedOnScreen(), true, false));
	}
}
