package dev.pneumono.client;

import dev.pneumono.core.HudLayout;
import dev.pneumono.core.Module;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;

/** The switch for uku's Armor HUD, a mod that comes with our install packs. {@code UkuArmorMixin} asks this before that mod shows anything. */
public final class ArmorDisplay extends Module {
	private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("ukus-armor-hud");

	ArmorDisplay() {
		super("armor", "Armor", "Your armor next to the hotbar, and a warning before a piece breaks. Made by the mod uku's Armor HUD", Category.HUD, LOADED);
	}

	/** Without the mod there is nothing to switch. */
	@Override
	public boolean hasTile() {
		return LOADED;
	}

	/** Baseline mode leaves other mods alone. */
	public boolean hides() {
		return !PneumonoClient.BASELINE && !on();
	}

	/** The mod's own settings: where the armor is, numbers instead of bars, and more. Only with the mod. */
	public Screen screen(Screen parent) {
		return UkuArmor.settings(parent);
	}

	/** Tells the layout where the armor is, so that no box is over it. The game's GUI unit is given in HUD units. */
	public void keepFree(HudLayout layout, float gameUnit) {
		if (LOADED) UkuArmor.keepFree(layout, gameUnit, on());
	}
}
