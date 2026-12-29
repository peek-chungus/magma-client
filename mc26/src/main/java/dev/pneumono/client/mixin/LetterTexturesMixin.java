package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Modules;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Letters from the same page of a font share one list of textures. The game makes one for each letter in every frame. */
@Mixin(GuiRenderer.class)
abstract class LetterTexturesMixin {
	@Unique private TextureSetup pneumono$page;

	/** The rest of the list, like the light texture, can only change between two frames. */
	@Inject(method = "prepare", at = @At("HEAD"))
	private void pneumono$newFrame(CallbackInfo info) {
		pneumono$page = null;
	}

	@WrapOperation(method = "addElementToMesh", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/gui/GuiElementRenderState;textureSetup()Lnet/minecraft/client/gui/render/TextureSetup;"), require = 0)
	private TextureSetup pneumono$share(GuiElementRenderState element, Operation<TextureSetup> make) {
		if (!(element instanceof GlyphRenderState letter) || !Modules.FAST_DRAWING.on()) return make.call(element);
		if (pneumono$page == null || pneumono$page.texure0() != letter.renderable().textureView()) pneumono$page = make.call(element);
		return pneumono$page;
	}
}
