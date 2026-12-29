package langtest.mixin;

import langtest.Route;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldOptions.class)
abstract class WorldOptionsMixin {
	/** Stands in for the random seed, so that every start makes the same world. */
	@Inject(method = "defaultWithRandomSeed", at = @At("HEAD"), cancellable = true)
	private static void langtest$seed(CallbackInfoReturnable<WorldOptions> info) {
		info.setReturnValue(new WorldOptions(Route.SEED, true, false));
	}
}
