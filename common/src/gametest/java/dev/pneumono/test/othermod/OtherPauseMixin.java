package dev.pneumono.test.othermod;

import dev.pneumono.test.OtherMod;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Essential has a small button at the lower left of the pause menu. */
@Mixin(PauseScreen.class)
abstract class OtherPauseMixin extends Screen {
	private OtherPauseMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void pneumono$smallButton(CallbackInfo info) {
		if (OtherMod.smallButton) addRenderableWidget(Button.builder(Component.literal("W"), b -> {}).bounds(50, height - 40, 20, 20).build());
	}
}
