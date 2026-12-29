package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.pneumono.client.TickCache;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;


import java.util.List;

/** Sorts and measures the player list once per tick. The game still draws it, so other mods can change how. */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabOverlayMixin {
	@WrapOperation(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;getPlayerInfos()Ljava/util/List;"), require = 0)
	private List<PlayerInfo> pneumono$players(PlayerTabOverlay list, Operation<List<PlayerInfo>> sort) {
		return TickCache.get(TickCache.Kind.PLAYER_LIST, this, () -> sort.call(list));
	}

	@WrapOperation(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;getNameForDisplay(Lnet/minecraft/client/multiplayer/PlayerInfo;)Lnet/minecraft/network/chat/Component;"), require = 0)
	private Component pneumono$name(PlayerTabOverlay list, PlayerInfo player, Operation<Component> name) {
		return TickCache.get(TickCache.Kind.NAME, player, () -> name.call(list, player));
	}

	@WrapOperation(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;"), require = 0)
	private List<FormattedCharSequence> pneumono$lines(Font font, FormattedText text, int width, Operation<List<FormattedCharSequence>> split) {
		return TickCache.get(TickCache.Kind.LINES, text, () -> split.call(font, text, width));
	}

	@WrapOperation(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;width(Lnet/minecraft/util/FormattedCharSequence;)I"), require = 0)
	private int pneumono$lineWidth(Font font, FormattedCharSequence line, Operation<Integer> width) {
		return TickCache.get(TickCache.Kind.WIDTH, line, () -> width.call(font, line));
	}

	@WrapOperation(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;width(Lnet/minecraft/network/chat/FormattedText;)I"), require = 0)
	private int pneumono$width(Font font, FormattedText text, Operation<Integer> width) {
		return TickCache.get(TickCache.Kind.WIDTH, text, () -> width.call(font, text));
	}
}
