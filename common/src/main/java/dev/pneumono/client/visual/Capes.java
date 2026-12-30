package dev.pneumono.client.visual;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.Locale;

/** Puts one of the client's own capes on the player, on this screen only. Nothing about it is sent anywhere. */
public final class Capes extends Module {
	public enum Design {
		VOLCANO, CRYSTAL, AURORA, MIDNIGHT, EMBER, FROST;

		public final String label = name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT);
	}

	private static final ClientAsset.Texture PLAIN_ELYTRA = new ClientAsset.ResourceTexture(Identifier.withDefaultNamespace("entity/equipment/wings/elytra"));

	public final Setting.Choice<Design> design = add(new Setting.Choice<>("design", "Design", Design.VOLCANO));
	public final Setting.Bool elytra = add(new Setting.Bool("elytra", "Also on elytra", true));

	private final ClientAsset.Texture[] textures = new ClientAsset.Texture[Design.values().length];
	private PlayerSkin lastSkin;
	private Design lastDesign;
	private boolean lastElytra;
	private boolean lastShown;
	private PlayerSkin result;

	public Capes() {
		super("capes", "Capes", "Wear a client cape. Only you can see it", Category.VISUAL, false);
		for (Design d : Design.values()) {
			textures[d.ordinal()] = new ClientAsset.ResourceTexture(Identifier.fromNamespaceAndPath("pneumono", "cape/" + d.name().toLowerCase(Locale.ROOT)));
		}
	}

	/** The side of the cape that others see, in front of the menu. It is 10 by 16 cells of the picture. */
	public void drawPreview(Draw draw, Design design, int x, int y, int cell) {
		draw.picture(textures[design.ordinal()].texturePath(), x, y, 10 * cell, 16 * cell, 1, 1, 10, 16, 64, 32);
	}

	/**
	 * The player's skin with the chosen cape. The last answer is kept, because this runs every frame.
	 * @param ownShown whether the player shows the cape of their account, which the game then also puts on the elytra
	 */
	public PlayerSkin dress(PlayerSkin skin, boolean ownShown) {
		if (skin == result) skin = lastSkin;
		if (!skin.equals(lastSkin) || design.get() != lastDesign || elytra.get() != lastElytra || ownShown != lastShown) {
			lastSkin = skin;
			lastShown = ownShown;
			lastDesign = design.get();
			lastElytra = elytra.get();
			ClientAsset.Texture cape = textures[lastDesign.ordinal()];
			ClientAsset.Texture wings = lastElytra ? cape : skin.elytra() != null ? skin.elytra() : ownShown && skin.cape() != null ? skin.cape() : PLAIN_ELYTRA;
			result = new PlayerSkin(skin.body(), cape, wings, skin.model(), skin.secure());
		}
		return result;
	}
}
