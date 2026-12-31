package dev.pneumono.client.mods;

import dev.pneumono.core.Module.Category;
import net.minecraft.client.Minecraft;

import java.util.List;

/** The mods for fights that come with our packs. All are off at first. Which of them a version of the game has is in pack/mods.json. */
public final class OtherMods {
	public static final CrystalOptimizer CRYSTALS = new CrystalOptimizer();
	/** {@code HeroAnchorMixin} asks it. */
	public static final OtherMod ANCHORS = new OtherMod("anchor_optimizer", "Anchor optimizer", "Takes a respawn anchor away the moment you blow it up, so you can place the next block "
			+ "without waiting for the server. Made by the mod Hero's Anchor Optimizer", Category.GAMEPLAY, "herosanchoroptimizer");
	public static final ConsumableOptimizer FOOD = new ConsumableOptimizer();
	public static final OtherMod SHIELD_FIXES = new OwnSwitchMod("shield_fixes", "Shield fixes", "You hear when a shield is hit or breaks, and see when other players really block. "
			+ "Made by the mod Shield Fixes", Category.VISUAL, "shieldfixes", "walksy.shieldfixes.config.ShieldFixesConfig", "modEnabled", null);
	/** {@code ImWhyShieldMixin} asks it. */
	public static final OtherMod SHIELD = new OtherMod("shield_optimizer", "Shield optimizer", "Your shield only goes up on your screen once it really blocks. "
			+ "Made by the mod ImWhy's Shield Optimizer", Category.VISUAL, "imwhys-shield-optimizer");
	public static final SkinLayers SKINS = new SkinLayers();
	public static final Hitboxes HITBOXES = new Hitboxes();

	public static final List<OtherMod> ALL = List.of(CRYSTALS, ANCHORS, FOOD, SHIELD_FIXES, SHIELD, SKINS, HITBOXES);

	private OtherMods() {}

	public static void tick(Minecraft mc) {
		for (OtherMod mod : ALL) mod.tick(mc);
	}
}
