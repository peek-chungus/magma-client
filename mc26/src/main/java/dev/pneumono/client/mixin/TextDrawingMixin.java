package dev.pneumono.client.mixin;

import dev.pneumono.client.Texts;
import org.spongepowered.asm.mixin.Mixin;

/** These two only draw the letters of a text, on the screen and in the world. */
@Mixin(targets = {"net.minecraft.client.gui.render.GuiRenderer$1", "net.minecraft.client.renderer.feature.TextFeatureRenderer$GlyphRenderer"})
abstract class TextDrawingMixin implements Texts.Drawing {}
