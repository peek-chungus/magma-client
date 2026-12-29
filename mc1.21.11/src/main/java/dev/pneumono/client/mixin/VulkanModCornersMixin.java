package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.client.PneumonoClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;

/**
 * Fixes white stripes on banners in VulkanMod 0.6.8. A banner's color is drawn right on top of its white cloth, at the same depth.
 * The graphics card rounds that depth, and only rounds it the same way if both have the same triangles with the same first corner.
 * VulkanMod starts the second triangle of a face at the first corner, but the game starts it at the third, and so do faces like the
 * color, which the game sorts by distance itself. Now all of them do.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.memory.buffer.index.AutoIndexBuffer", remap = false)
abstract class VulkanModCornersMixin {
	/** The corners of every face were 0 1 2, 0 2 3 and become 0 1 2, 2 3 0. This runs only once, when the game starts. */
	@ModifyReturnValue(method = "genQuadIndices", at = @At("RETURN"), require = 0)
	private static ByteBuffer pneumono$startAtThirdCorner(ByteBuffer faces) {
		if (PneumonoClient.BASELINE) return faces;
		ShortBuffer corners = faces.asShortBuffer();
		for (int i = 3; i + 2 < corners.limit(); i += 6) {
			short first = corners.get(i);
			corners.put(i, corners.get(i + 1)).put(i + 1, corners.get(i + 2)).put(i + 2, first);
		}
		return faces;
	}

	/** The same for big models, whose corners don't fit into 16 bits. */
	@ModifyReturnValue(method = "genIntQuadIndices", at = @At("RETURN"), require = 0)
	private static ByteBuffer pneumono$startAtThirdCornerInBigModels(ByteBuffer faces) {
		if (PneumonoClient.BASELINE) return faces;
		IntBuffer corners = faces.asIntBuffer();
		for (int i = 3; i + 2 < corners.limit(); i += 6) {
			int first = corners.get(i);
			corners.put(i, corners.get(i + 1)).put(i + 1, corners.get(i + 2)).put(i + 2, first);
		}
		return faces;
	}
}
