package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.PackShaders;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(ShaderManager.class)
abstract class PackShadersMixin {
	/** The game does this in the background. The first names are the ones in 26.4.1, the second ones those in 1.21.11. */
	@ModifyExpressionValue(method = {"loadConfigs", "prepare"}, at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/ResourceManager;listResources(Ljava/lang/String;Lnet/minecraft/server/packs/resources/ResourceManager$Selector;)Ljava/util/Map;"),
			@At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/ResourceManager;listResources(Ljava/lang/String;Ljava/util/function/Predicate;)Ljava/util/Map;")})
	private static Map<Identifier, Resource> pneumono$found(Map<Identifier, Resource> shaders) {
		PackShaders.found(shaders);
		return shaders;
	}

	@Inject(method = "apply", at = @At("HEAD"))
	private void pneumono$loaded(CallbackInfo info) {
		PackShaders.loaded();
	}
}
