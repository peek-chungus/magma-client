package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.Skins;
import dev.pneumono.client.platform.SkinPage;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Players and heads are drawn with one big picture that has all of theirs in it, see {@link Skins}. */
@Mixin(SubmitNodeCollection.class)
abstract class SkinsMixin {
	/** Has to come before the other one, because it looks at what that one changes. */
	@ModifyVariable(method = "submitModel", at = @At("HEAD"), argsOnly = true, order = 900, require = 0)
	private TextureAtlasSprite pneumono$place(TextureAtlasSprite part, @Local(argsOnly = true) Model<?> model, @Local(argsOnly = true) RenderType type, @Local(argsOnly = true, ordinal = 2) int color) {
		return part == null ? Skins.place(type, model, color) : part;
	}

	@ModifyVariable(method = "submitModel", at = @At("HEAD"), argsOnly = true, order = 1100, require = 0)
	private RenderType pneumono$type(RenderType type, @Local(argsOnly = true) TextureAtlasSprite part) {
		return part instanceof SkinPage.Place place ? place.type() : type;
	}
}
