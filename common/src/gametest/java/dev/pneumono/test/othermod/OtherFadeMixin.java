package dev.pneumono.test.othermod;

import dev.pneumono.test.OtherMod;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Remove Reloading Screen does this, and Dark Loading Screen does without the {@code require}, which stops the game from starting. */
@Mixin(value = LoadingOverlay.class, priority = 999)
abstract class OtherFadeMixin {
	@ModifyConstant(method = {"fadeOutAnim", "render"}, constant = @Constant(floatValue = 1000), require = 0)
	private float pneumono$otherFade(float normal) {
		return OtherMod.fade == 0 ? normal : OtherMod.fade;
	}
}
