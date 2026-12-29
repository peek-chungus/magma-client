package dev.pneumono.client.mixin;

import dev.pneumono.client.early.Practice;
import net.minecraft.world.level.block.entity.FuelValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FuelValues.class)
abstract class FuelValuesMixin {
	/**
	 * Lithium remembers a few facts about every block. It works them out when the first block is placed, and again at the end of this,
	 * when the tags of a world have arrived. The first must not go on while the second does, or old facts could end up on top.
	 */
	@Inject(method = "vanillaBurnTimes(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/world/flag/FeatureFlagSet;I)Lnet/minecraft/world/level/block/entity/FuelValues;", at = @At("HEAD"))
	private static void pneumono$afterPractice(CallbackInfoReturnable<FuelValues> info) {
		Practice.waitForFirstChunk();
	}
}
