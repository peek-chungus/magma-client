package dev.pneumono.client.mixin;

import dev.pneumono.client.OtherMods;
import dev.pneumono.client.Texts;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the letters of a text that is kept in {@link Texts} to the screen in as few pieces as possible. */
@Mixin(targets = "net.minecraft.client.gui.Font$PreparedTextBuilder")
abstract class PreparedTextMixin implements Texts.Prepared {
	@Unique private TextRenderable[] pneumono$runs;

	@Override
	public void pneumono$runs(TextRenderable[] runs) {
		pneumono$runs = runs;
	}

	@Inject(method = "visit", at = @At("HEAD"), cancellable = true, require = 0)
	private void pneumono$draw(Font.GlyphVisitor screen, CallbackInfo info) {
		if (pneumono$runs == null || !(screen instanceof Texts.Drawing) || OtherMods.change(screen.getClass())) return;
		for (TextRenderable run : pneumono$runs) screen.acceptEffect(run);
		info.cancel();
	}
}
