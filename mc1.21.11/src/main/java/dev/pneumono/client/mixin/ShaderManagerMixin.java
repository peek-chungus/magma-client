package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.LighterShaders;
import dev.pneumono.client.platform.Pipelines;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

@Mixin(ShaderManager.class)
abstract class ShaderManagerMixin {
	@ModifyExpressionValue(method = "loadShader", at = @At(value = "INVOKE", target = "Lorg/apache/commons/io/IOUtils;toString(Ljava/io/Reader;)Ljava/lang/String;", remap = false))
	private static String pneumono$lighter(String shader) {
		return LighterShaders.lighter(shader);
	}

	@Inject(method = "apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("TAIL"))
	private void pneumono$loaded(CallbackInfo info) {
		Pipelines.shadersLoaded();
	}

	/**
	 * When the game can't load an effect, it switches off all resource packs. That has to wait until it really needs the effect,
	 * which for glowing outlines may be never. Leaving here means that it tries again then.
	 */
	@Inject(method = "getPostChain", at = @At(value = "INVOKE", target = "Lorg/slf4j/Logger;error(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V", remap = false), cancellable = true)
	private void pneumono$notNeededYet(Identifier id, Set<Identifier> targets, CallbackInfoReturnable<PostChain> info) {
		if (Pipelines.loadingAhead()) info.setReturnValue(null);
	}
}
