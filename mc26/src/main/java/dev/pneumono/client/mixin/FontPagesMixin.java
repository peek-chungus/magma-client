package dev.pneumono.client.mixin;

import dev.pneumono.client.Texts;
import net.minecraft.client.gui.font.GlyphStitcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A new resource pack or language can change every font. The old pages are gone right after this, so no text may keep letters from them. */
@Mixin(GlyphStitcher.class)
abstract class FontPagesMixin {
	@Inject(method = "reset", at = @At("HEAD"))
	private void pneumono$forget(CallbackInfo info) {
		Texts.forget();
	}
}
