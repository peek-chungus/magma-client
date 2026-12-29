package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.TickCache;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Puts the names over players and mobs together once per tick. The game does it in every frame, and then also works out the order of their letters again. */
@Mixin(EntityRenderer.class)
abstract class NameTagMixin {
	@WrapOperation(method = "getNameTag", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getDisplayName()Lnet/minecraft/network/chat/Component;"), require = 0)
	private Component pneumono$name(Entity entity, Operation<Component> make) {
		return TickCache.get(TickCache.Kind.NAME_TAG, entity, () -> make.call(entity));
	}

	/** Often the health, on servers that show it. */
	@WrapOperation(method = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;belowNameDisplay()Lnet/minecraft/network/chat/Component;"), require = 0)
	private Component pneumono$belowName(Entity entity, Operation<Component> make) {
		return TickCache.get(TickCache.Kind.BELOW_NAME, entity, () -> make.call(entity));
	}
}
