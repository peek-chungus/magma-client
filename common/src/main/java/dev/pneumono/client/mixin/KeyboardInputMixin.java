package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.Modules;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** Answers for the sprint key only, so that everything else about sprinting is up to the game. */
@Mixin(KeyboardInput.class)
abstract class KeyboardInputMixin {
	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z", ordinal = 0),
			slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/client/Options;keySprint:Lnet/minecraft/client/KeyMapping;")))
	private boolean pneumono$alwaysSprint(boolean down) {
		return down || Modules.SPRINT_TOGGLE.holds();
	}
}
