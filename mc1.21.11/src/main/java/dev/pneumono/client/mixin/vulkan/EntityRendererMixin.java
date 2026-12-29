package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.vulkan.DrawnParts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * VulkanMod does not draw a mob or player if the part of the world with their middle in it is hidden. That also took away what the
 * game shows through walls, which is the outline of who glows and the name of a player, and heads that look over the top of a wall.
 */
@Mixin(value = EntityRenderer.class, priority = 1100)
abstract class EntityRendererMixin {
	@WrapOperation(method = "shouldRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/culling/Frustum;isVisible(Lnet/minecraft/world/phys/AABB;)Z"))
	private boolean pneumono$seenAnyway(Frustum view, AABB room, Operation<Boolean> visible, @Local(argsOnly = true) Entity entity) {
		if (visible.call(view, room)) return true;
		return !PneumonoClient.BASELINE && view.isVisible(room)
				&& (entity.shouldShowName() || Minecraft.getInstance().shouldEntityAppearGlowing(entity) || DrawnParts.touch(room));
	}
}
