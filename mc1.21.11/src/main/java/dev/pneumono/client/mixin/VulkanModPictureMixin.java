package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.pneumono.client.platform.MobPicture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whatever changes a texture, {@link MobPicture} no longer knows what is on it. The two ways it does know say so afterwards. */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.engine.VkCommandEncoder", remap = false)
abstract class VulkanModPictureMixin {
	@Inject(method = "writeToTexture*", at = @At("HEAD"), require = 0)
	private void pneumono$forget(CallbackInfo info, @Local(argsOnly = true) GpuTexture texture) {
		((MobPicture.Holder) texture).pneumono$picture(null);
	}
}
