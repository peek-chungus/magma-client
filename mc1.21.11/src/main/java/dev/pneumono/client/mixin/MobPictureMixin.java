package dev.pneumono.client.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import dev.pneumono.client.platform.MobBoxes;
import dev.pneumono.client.platform.MobPicture;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Looks at the picture of a mob while the game still has it. */
@Mixin(ReloadableTexture.class)
abstract class MobPictureMixin extends AbstractTexture {
	@Shadow @Final private Identifier resourceId;

	@Inject(method = "doLoad", at = @At("RETURN"), require = 0)
	private void pneumono$look(NativeImage image, CallbackInfo info) {
		if (!MobBoxes.ON || !resourceId.getPath().startsWith("textures/entity/")) return;
		((MobPicture.Holder) texture).pneumono$picture(new MobPicture(image).read());
	}
}
