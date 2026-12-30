package dev.pneumono.client.visual;

import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.Module;
import net.minecraft.client.renderer.fog.FogData;

/**
 * Takes away the fog of open air: at the edge of the view, in the Nether and in rain. Water, lava, powder snow, Blindness, Darkness
 * and bosses keep theirs, because that is part of the game and not only its look. The fog editor goes first while it is on.
 */
public final class NoFog extends Module {
	/** In blocks. Further than anything is drawn, and still exact enough for the shaders to count with. */
	private static final float FAR = 1_000_000;

	public NoFog() {
		super("no_fog", "No fog", "Removes fog in the distance, in the Nether and in rain. Fog in water, in lava and from Blindness stays", Category.VISUAL, true);
	}

	/** The sky and the clouds fade out with distances of their own, which make the horizon. Those stay. */
	public void apply(FogData fog) {
		if (Modules.FOG.on() || Game.bossFog()) return;
		fog.environmentalStart = FAR;
		fog.environmentalEnd = 2 * FAR;
	}

	/** Where the fog at the edge of the view starts or ends. The game only works that out after everything else, and for every kind of fog. */
	public float edge(FogData fog, float normal) {
		return on() && fog.environmentalStart == FAR ? fog.environmentalStart + normal : normal;
	}
}
