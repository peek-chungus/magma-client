package dev.pneumono.client.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SkinTextureDownloader.class)
public interface SkinTextureDownloaderAccessor {
	/** Makes the missing half of old pictures, and closes holes in the body. */
	@Invoker("processLegacySkin")
	static NativeImage pneumono$finish(NativeImage image, String address) {
		throw new AssertionError();
	}
}
