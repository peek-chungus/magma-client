package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.gui.ClientTitleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Shows the client's title screen wherever the game would show its own. Any other screen passes through. */
@Mixin(Minecraft.class)
abstract class TitleScreenSwapMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen pneumono$swapTitle(Screen screen) {
		return ClientTitleScreen.swap(screen);
	}

	/** The game makes a title screen itself when asked for no screen outside a world. */
	@ModifyExpressionValue(method = "setScreen", at = @At(value = "NEW", target = "()Lnet/minecraft/client/gui/screens/TitleScreen;"))
	private TitleScreen pneumono$swapNewTitle(TitleScreen screen) {
		return (TitleScreen) ClientTitleScreen.swap(screen);
	}
}
