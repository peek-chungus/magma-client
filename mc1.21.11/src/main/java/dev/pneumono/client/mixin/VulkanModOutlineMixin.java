package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.PneumonoClient;
import net.minecraft.util.ARGB;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fixes glowing outlines in VulkanMod 0.6.8, which swapped red and blue: on a server with teams, the red team glowed blue and the
 * blue team glowed red. Its own fast way to write a vertex wants the color in another order than the game keeps it, and it converts
 * the color everywhere but here.
 * <p>
 * The method comes from a mixin of VulkanMod, so this one has to be applied after it.
 */
@Mixin(targets = "net.minecraft.client.renderer.OutlineBufferSource$EntityOutlineGenerator", priority = 1500)
abstract class VulkanModOutlineMixin {
	@ModifyExpressionValue(method = "vertex(FFFIFFIII)V", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/OutlineBufferSource$EntityOutlineGenerator;color:I", opcode = Opcodes.GETFIELD, remap = true), remap = false, require = 0)
	private int pneumono$color(int argb) {
		return PneumonoClient.BASELINE ? argb : ARGB.toABGR(argb);
	}
}
