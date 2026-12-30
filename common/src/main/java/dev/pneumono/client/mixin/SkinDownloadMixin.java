package dev.pneumono.client.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import dev.pneumono.client.Skins;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

/** Tells {@link Skins} where the pictures of players and heads are, and what is in them. */
@Mixin(SkinTextureDownloader.class)
abstract class SkinDownloadMixin {
	@Inject(method = "downloadAndRegisterSkin", at = @At("HEAD"), require = 0)
	private void pneumono$remember(Identifier name, Path file, String address, boolean finish, CallbackInfoReturnable<?> info) {
		if (finish) Skins.remember(name, file, address);
	}

	/** Comes before the mod Ears, which does the rest in its own way. */
	@Inject(method = "registerTextureInManager", at = @At("HEAD"), order = 500, require = 0)
	private void pneumono$look(ClientAsset.Texture picture, NativeImage image, CallbackInfoReturnable<?> info) {
		Skins.look(picture.texturePath(), image);
	}
}
