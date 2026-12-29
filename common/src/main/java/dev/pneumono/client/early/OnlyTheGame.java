package dev.pneumono.client.early;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.List;

/** What other mods add to the land may count on the game doing its steps one after the other, and exactly as always. */
public final class OnlyTheGame {
	/** No mod has a kind of land, plant or building of its own, and none makes several chunks at a time in a way of its own. */
	public static final boolean MAKES_LAND = List.of("c2me", "moonrise").stream().noneMatch(FabricLoader.getInstance()::isModLoaded)
			&& BuiltInRegistries.REGISTRY.entrySet().stream().filter(entry -> entry.getKey().identifier().getPath().startsWith("worldgen/"))
			.allMatch(entry -> entry.getValue().keySet().stream().allMatch(key -> key.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)));

	private OnlyTheGame() {}
}
