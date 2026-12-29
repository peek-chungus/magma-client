package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.TickCache;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A mob called Dinnerbone stands on its head, so the game puts the plain text of every name together in every frame. Once per tick is enough. */
@Mixin(LivingEntityRenderer.class)
abstract class NameTextMixin {
	@WrapOperation(method = "isEntityUpsideDown", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/Component;getString(I)Ljava/lang/String;"), require = 0)
	private String pneumono$once(Component name, int most, Operation<String> text) {
		return TickCache.get(TickCache.Kind.NAME_TEXT, name, () -> text.call(name, most));
	}
}
