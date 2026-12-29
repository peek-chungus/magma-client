package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.pneumono.client.PneumonoClient;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fixes a crash in VulkanMod 0.6.8 next to mods that clear textures of their own, like FancyMenu for its smooth text. VulkanMod clears
 * them all through one framebuffer, and it starts drawing there before it attaches the new texture. So it drew into the last one first,
 * which can be gone by then. This attaches the new one before that.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.engine.VkCommandEncoder", remap = false)
abstract class VulkanModClearMixin {
	@WrapOperation(method = "clearColorTexture", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/gl/VkGlFramebuffer;bindFramebuffer(II)V"), require = 0)
	private void pneumono$attachFirst(int target, int id, Operation<Void> bind, @Local(argsOnly = true) GpuTexture texture) {
		if (!PneumonoClient.BASELINE && texture instanceof GlTexture next) pneumono$attach(id, next.glId());
		bind.call(target, id);
	}

	/** By name, because VulkanMod is not there when this compiles. */
	@Unique
	private static void pneumono$attach(int id, int texture) {
		try {
			Class<?> type = Class.forName("net.vulkanmod.gl.VkGlFramebuffer");
			Object framebuffer = type.getMethod("getFramebuffer", int.class).invoke(null, id);
			type.getMethod("setAttachmentTexture", int.class, int.class).invoke(framebuffer, GL30.GL_COLOR_ATTACHMENT0, texture);
		} catch (ReflectiveOperationException e) {
			PneumonoClient.LOGGER.warn("VulkanMod changed, so clearing a texture may crash the game", e);
		}
	}
}
