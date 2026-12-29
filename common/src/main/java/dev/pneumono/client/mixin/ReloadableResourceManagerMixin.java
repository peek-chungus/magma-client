package dev.pneumono.client.mixin;

import dev.pneumono.client.ReloadStep;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.concurrent.Executor;

@Mixin(ReloadableResourceManager.class)
abstract class ReloadableResourceManagerMixin {
	/** The first one is for the threads in the background, the second one is the game itself. */
	@ModifyVariable(method = "createReload", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private Executor pneumono$steps(Executor game) {
		return ReloadStep.on(game);
	}
}
