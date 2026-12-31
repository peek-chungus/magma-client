package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.mods.OtherMods;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** ImWhy's Shield Optimizer asks this class whether the shield is up. While our tile is off, the answer is the game's own. */
@Pseudo
@Mixin(targets = "com.imwhy.shieldoptimizer.ShieldAnimationState", remap = false)
abstract class ImWhyShieldMixin {
	@ModifyReturnValue(method = "shouldRenderUseAnimation", at = @At("RETURN"))
	private static boolean pneumono$hand(boolean up, @Local(argsOnly = true) AbstractClientPlayer player) {
		return OtherMods.SHIELD.off() ? player.isUsingItem() : up;
	}

	/** The same as in the game's IsUsingItem. */
	@ModifyReturnValue(method = "shouldUseBlockingModel", at = @At("RETURN"))
	private static boolean pneumono$model(boolean up, @Local(argsOnly = true) LivingEntity holder, @Local(argsOnly = true) ItemStack stack) {
		return OtherMods.SHIELD.off() ? holder != null && holder.isUsingItem() && holder.getUseItem() == stack : up;
	}
}
