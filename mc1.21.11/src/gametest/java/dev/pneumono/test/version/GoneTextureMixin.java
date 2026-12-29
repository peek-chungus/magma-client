package dev.pneumono.test.version;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drawing into a texture that is gone crashes the game only sometimes, once its memory is used for something else. This notices it every time. */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.framebuffer.Framebuffer", remap = false)
abstract class GoneTextureMixin {
	@Inject(method = "beginRenderPass", at = @At("HEAD"))
	private void pneumono$check(CallbackInfo info) throws ReflectiveOperationException {
		Object texture = getClass().getMethod("getColorAttachment").invoke(this);
		if (texture != null && (long) texture.getClass().getMethod("getId").invoke(texture) == 0) throw new AssertionError("VulkanMod draws into a texture that is gone");
	}
}
