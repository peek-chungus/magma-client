package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.Modules;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.ToggleKeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Answers for the game's own "Toggle" control option, so the game does the rest. */
@Mixin(ToggleKeyMapping.class)
abstract class ToggleKeyMappingMixin extends KeyMapping {
	private ToggleKeyMappingMixin(String name, InputConstants.Type type, int value, Category category) {
		super(name, type, value, category);
	}

	@ModifyExpressionValue(method = {"shouldSetOnIngameFocus", "setDown", "release", "shouldRestoreStateOnScreenClosed"},
			at = @At(value = "INVOKE", target = "Ljava/util/function/BooleanSupplier;getAsBoolean()Z"))
	private boolean pneumono$toggle(boolean toggle) {
		return toggle || Modules.SPRINT_TOGGLE.toggles(getName());
	}
}
