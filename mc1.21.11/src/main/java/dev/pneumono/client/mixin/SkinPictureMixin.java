package dev.pneumono.client.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import dev.pneumono.client.platform.MobBoxes;
import dev.pneumono.client.platform.MobPicture;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The skins of players come from the internet and are put together by the game, so they are this kind of picture. */
@Mixin(DynamicTexture.class)
abstract class SkinPictureMixin extends AbstractTexture {
	@Shadow private NativeImage pixels;
	@Unique private int pneumono$changes;

	@Inject(method = "upload", at = @At("RETURN"), require = 0)
	private void pneumono$look(CallbackInfo info) {
		// A picture that keeps changing is not worth looking at each time.
		if (MobBoxes.ON && texture != null && pixels != null && pneumono$changes++ < 5) ((MobPicture.Holder) texture).pneumono$picture(new MobPicture(pixels));
	}
}
