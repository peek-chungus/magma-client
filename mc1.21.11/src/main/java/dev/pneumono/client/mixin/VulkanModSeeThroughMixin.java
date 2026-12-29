package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.client.PneumonoClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Whether you can look through a part of the world depends on the sides it is seen from. VulkanMod 0.6.8 only thought of the side that its
 * search came from first, so whatever is only in view through one of the others could be missing.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.chunk.RenderSection", remap = false)
abstract class VulkanModSeeThroughMixin {
	/** For each side, eight bits that say which sides you can see from there. */
	@Shadow public long visibility;
	/** The ways that the search came in, one bit each. */
	@Shadow public byte sourceDirs;

	@ModifyReturnValue(method = "getVisibilityDirs", at = @At("RETURN"), require = 0)
	private byte pneumono$fromAllSides(byte out) {
		if (PneumonoClient.BASELINE) return out;
		for (int in = sourceDirs & 63; in != 0; in &= in - 1) out |= (byte) (visibility >> ((Integer.numberOfTrailingZeros(in) ^ 1) << 3));
		return out;
	}
}
