package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class IconProbe {
	@Inject(method = "renderItemToAtlas", at = @At("HEAD"))
	private void pneumono$count(CallbackInfo info) {
		Work.icons++;
	}
}
