package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.pneumono.client.Modules;
import dev.pneumono.client.TickCache;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;


import java.util.Collection;
import java.util.List;
import java.util.function.IntFunction;
import java.util.stream.Stream;

/** Sorts and measures the sidebar once per tick. The game still draws it, so other mods can change how. */
@Mixin(Gui.class)
abstract class SidebarMixin {
	@WrapOperation(method = "displayScoreboardSidebar", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/scores/Scoreboard;listPlayerScores(Lnet/minecraft/world/scores/Objective;)Ljava/util/Collection;"), require = 0)
	private Collection<PlayerScoreEntry> pneumono$scores(Scoreboard scoreboard, Objective objective, Operation<Collection<PlayerScoreEntry>> list) {
		return TickCache.get(TickCache.Kind.SIDEBAR, this) != null ? List.of() : list.call(scoreboard, objective);
	}

	@WrapOperation(method = "displayScoreboardSidebar", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;toArray(Ljava/util/function/IntFunction;)[Ljava/lang/Object;"), require = 0)
	private Object[] pneumono$rows(Stream<?> rows, IntFunction<?> array, Operation<Object[]> sort) {
		Object[] sorted = TickCache.get(TickCache.Kind.SIDEBAR, this, () -> sort.call(rows, array));
		Modules.SIDEBAR_AND_CHAT.rows(sorted.length);
		return sorted;
	}

	@WrapOperation(method = "displayScoreboardSidebar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;width(Lnet/minecraft/network/chat/FormattedText;)I"), require = 0)
	private int pneumono$width(Font font, FormattedText text, Operation<Integer> width) {
		return TickCache.get(TickCache.Kind.WIDTH, text, () -> width.call(font, text));
	}
}
