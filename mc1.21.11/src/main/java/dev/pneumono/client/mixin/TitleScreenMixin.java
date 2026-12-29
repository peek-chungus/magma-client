package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.PlainScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;

/** Lets our title screen draw what every screen draws. Mods like Essential add their own things to that. */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin extends Screen implements PlainScreen {
	private TitleScreenMixin(Component title) {
		super(title);
	}

	@Override
	public void pneumono$drawPlain(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		super.render(graphics, mouseX, mouseY, partialTicks);
	}
}
