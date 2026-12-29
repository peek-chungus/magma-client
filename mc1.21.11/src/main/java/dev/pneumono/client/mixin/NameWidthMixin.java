package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.TickCache;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Measures the name over a player or a mob once per tick, not in every frame. */
@Mixin(NameTagFeatureRenderer.Storage.class)
abstract class NameWidthMixin {
	@WrapOperation(method = "add", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;width(Lnet/minecraft/network/chat/FormattedText;)I"), require = 0)
	private int pneumono$once(Font font, FormattedText name, Operation<Integer> width) {
		return TickCache.get(TickCache.Kind.NAME_WIDTH, name, () -> width.call(font, name));
	}
}
