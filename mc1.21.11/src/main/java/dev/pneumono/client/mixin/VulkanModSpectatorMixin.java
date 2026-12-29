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
 * Fixes chests, signs, beds and banners that vanished in VulkanMod 0.6.8 whenever a spectator's eyes were inside a block. It then
 * draws every part of the world in view, but forgot to write down which of them have such blocks.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.chunk.graph.SectionGraph", remap = false)
abstract class VulkanModSpectatorMixin {
	@Unique private static Method pneumono$hasChests;
	@Unique private static boolean pneumono$changed;

	@WrapOperation(method = "updateRenderChunksSpectator", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/render/chunk/RenderSection;isDirty()Z"), require = 0)
	private boolean pneumono$writeDownChests(@Coerce Object part, Operation<Boolean> isDirty) {
		if (!PneumonoClient.BASELINE && !pneumono$changed) {
			try {
				if (pneumono$hasChests == null) pneumono$hasChests = part.getClass().getMethod("containsBlockEntities");
				if ((boolean) pneumono$hasChests.invoke(part)) {
					Object list = getClass().getMethod("getBlockEntitiesSections").invoke(this);
					list.getClass().getMethod("ensureCapacity", int.class).invoke(list, 1);
					list.getClass().getMethod("add", Object.class).invoke(list, part);
				}
			} catch (ReflectiveOperationException e) {
				pneumono$changed = true;
				PneumonoClient.LOGGER.warn("VulkanMod changed, so spectators may not see chests while they are inside a block", e);
			}
		}
		return isDirty.call(part);
	}
}
