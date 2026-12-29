package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.Pipelines;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$PostChainCache")
abstract class PostChainCacheMixin {
	@Shadow @Final private Map<Identifier, Optional<PostChain>> postChains;

	/** Forgets an effect that {@link Pipelines} did not get done in time. */
	@Inject(method = "getOrLoadPostChain", at = @At("HEAD"))
	private void pneumono$loadAgain(Identifier id, Set<Identifier> targets, CallbackInfoReturnable<PostChain> info) {
		if (!Pipelines.loadAgain(id)) return;
		Optional<PostChain> unfinished = postChains.remove(id);
		if (unfinished != null) unfinished.ifPresent(PostChain::close);
	}
}
