package dev.pneumono.client.mods;

import net.minecraft.client.Minecraft;

/** The switch for Walksy's Consumable Optimizer. {@code WalksyServersMixin} asks it before servers hear of it. */
public final class ConsumableOptimizer extends OwnSwitchMod {
	public final AnnouncedMod servers = new AnnouncedMod();

	ConsumableOptimizer() {
		super("consumable_optimizer", "Consumable optimizer", "Food and golden apples are eaten on time, even with a high ping. "
				+ "Servers can see that you have it. Made by the mod Consumable Optimizer", Category.GAMEPLAY,
				"consumableoptimizer", "walksy.consumableoptimizer.config.ConsumableOptimizerConfig", "modEnabled", null);
	}

	@Override
	void switched(Minecraft mc, boolean first) {
		super.switched(mc, first);
		servers.set(on());
	}
}
