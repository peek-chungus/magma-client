package dev.pneumono.test.othermod;

import de.keksuccino.fancymenu.LogoStandIn;
import dev.pneumono.test.OtherMod;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FancyMenu has widgets draw what the game's title screen draws itself, so that they can be moved. */
@Mixin(TitleScreen.class)
abstract class OtherLogoMixin extends Screen {
	private OtherLogoMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("RETURN"))
	private void pneumono$otherLogo(CallbackInfo info) {
		if (!OtherMod.logo) return;
		LogoStandIn logo = addRenderableWidget(new LogoStandIn());
		logo.setPosition(width / 2, 30);
		OtherMod.logos++;
	}
}
