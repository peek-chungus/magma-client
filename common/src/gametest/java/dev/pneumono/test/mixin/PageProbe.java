package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.client.gui.render.TextureSetup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TextureSetup.class)
abstract class PageProbe {
	@Inject(method = "singleTextureWithLightmap", at = @At("HEAD"))
	private static void pneumono$count(CallbackInfoReturnable<?> info) {
		Work.pages++;
	}
}
