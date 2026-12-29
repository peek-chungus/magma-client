package dev.pneumono.test;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;

/** Textures on the graphics card. Made differently in each Minecraft version. */
final class Textures {
	private Textures() {}

	/** Makes a texture, clears it, and throws it away. Returns it, to see when it is gone. */
	static Object clearOne() {
		try (GpuTexture texture = RenderSystem.getDevice().createTexture("test", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, 64, 64, 1, 1)) {
			RenderSystem.getDevice().createCommandEncoder().clearColorTexture(texture, 0);
			return texture;
		}
	}
}
