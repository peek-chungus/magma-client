package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.PneumonoClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

import java.lang.reflect.Method;

/**
 * Fixes blocks and light that keep their old look in Sodium 0.8.15 and 0.9.4. When something changes, Sodium draws that part of the world
 * again, but not if it was never drawn before, because then the first drawing is still to come. If the first drawing has already
 * started, though, it does not know the change, and nothing draws it later. So a block that changes right after its part of the world
 * loaded stayed wrong until something near it changed again.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
abstract class SodiumLostChangeMixin {
	@Unique private static Method pneumono$waiting;

	@WrapOperation(method = "scheduleRebuild", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;isBuilt()Z"), require = 0)
	private boolean pneumono$alsoWhileDrawing(@Coerce Object section, Operation<Boolean> isBuilt) {
		return isBuilt.call(section) || !PneumonoClient.BASELINE && pneumono$isStarted(section);
	}

	/** What is not drawn yet waits for its first drawing, until that starts. */
	@Unique
	private static boolean pneumono$isStarted(Object section) {
		try {
			// By name, because Sodium is not there when this compiles.
			if (pneumono$waiting == null) pneumono$waiting = section.getClass().getMethod("getPendingUpdate");
			return (int) pneumono$waiting.invoke(section) == 0;
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}
}
