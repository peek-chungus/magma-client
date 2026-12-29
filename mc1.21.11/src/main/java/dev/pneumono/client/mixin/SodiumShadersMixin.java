package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.client.LighterShaders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Sodium 0.8.15 loads its shaders by itself. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader", remap = false)
abstract class SodiumShadersMixin {
	@ModifyReturnValue(method = "getShaderSource", at = @At("RETURN"), require = 0)
	private static String pneumono$lighter(String shader) {
		return LighterShaders.lighter(shader);
	}
}
