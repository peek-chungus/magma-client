package dev.pneumono.test.othermod;

import dev.pneumono.test.OtherMod;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Force Close Loading Screen puts a title screen of its own in the place of every other. The two versions show screens in different classes. */
@Mixin(targets = {"net.minecraft.client.gui.Gui", "net.minecraft.client.Minecraft"})
abstract class OtherTitleMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, require = 0)
	private Screen pneumono$otherTitle(Screen screen) {
		return OtherMod.ownTitle && screen instanceof TitleScreen ? new OtherMod.Title() : screen;
	}
}
