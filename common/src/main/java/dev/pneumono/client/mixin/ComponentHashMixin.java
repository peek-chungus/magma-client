package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.client.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * What every item of a kind has in common, such as its name and how strong it is. It never changes, but the game computed the hash of
 * all of it again and again: about ten times for each of the 1,700 items in the creative inventory.
 */
@Mixin(targets = "net.minecraft.core.component.DataComponentMap$Builder$SimpleMap")
abstract class ComponentHashMixin {
	/** 0 as long as nobody needed it. */
	@Unique private int pneumono$hash;

	@Inject(method = "hashCode", at = @At("HEAD"), cancellable = true)
	private void pneumono$known(CallbackInfoReturnable<Integer> info) {
		if (pneumono$hash != 0 && Modules.FEWER_FREEZES.on()) info.setReturnValue(pneumono$hash);
	}

	@ModifyReturnValue(method = "hashCode", at = @At("RETURN"))
	private int pneumono$remember(int hash) {
		return pneumono$hash = hash;
	}
}
