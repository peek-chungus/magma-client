package dev.pneumono.test.version;

import com.mojang.authlib.services.MinecraftServicesDiscoveryService;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** This version asks Mojang's server where skins may come from. Without the internet, a test would see none at all. */
@Mixin(value = MinecraftServicesDiscoveryService.class, remap = false)
abstract class SkinAddressMixin {
	@Inject(method = "isAllowedTextureDomain", at = @At("HEAD"), cancellable = true)
	private void pneumono$allow(String address, CallbackInfoReturnable<Boolean> info) {
		if (address.startsWith("http://textures.minecraft.net/texture/")) info.setReturnValue(true);
	}
}
