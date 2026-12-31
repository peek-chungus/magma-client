package dev.pneumono.client;

import dev.pneumono.core.Config;
import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;

import java.util.ArrayList;
import java.util.List;

/** The small changes that many players get from a resource pack, to see more in a fight. The rest of the game looks as always. */
public final class ClearView extends Module {
	public final Setting.Bool lowFire = add(new Setting.Bool("low_fire", "Low fire", true));
	public final Setting.Num drop = add(new Setting.Num("drop", "How low the fire is", 0.25, 0.05, 0.5, 0.05));
	public final Setting.Bool noExplosions = add(new Setting.Bool("no_explosions", "No explosion particles", true));
	public final Setting.Num totem = add(new Setting.Num("totem", "Totem animation (%)", 50, 10, 100, 5));
	public final Setting.Num totemParticles = add(new Setting.Num("totem_particles", "Totem particles (%)", 50, 10, 100, 5));
	public final Setting.Num shield = add(new Setting.Num("shield", "Shield in your hand (%)", 70, 30, 100, 5));

	ClearView() {
		super(Config.CLEAR_VIEW, "Clear view", "Small changes as in a texture pack: low fire, no explosion particles, a smaller totem and shield. Pick them in its settings", Category.VISUAL, false);
	}

	/** How far the flames in front of the camera are moved down. */
	public float fireDrop() {
		return on() && lowFire.get() ? drop.get().floatValue() : 0;
	}

	public boolean hidesExplosions() {
		return on() && noExplosions.get();
	}

	/** The part of its normal size that something has, 1 while the feature is off. */
	public float size(Setting.Num percent) {
		return on() ? percent.get().floatValue() / 100 : 1;
	}

	@Override
	public List<Setting<?>> shownSettings() {
		List<Setting<?>> shown = new ArrayList<>(settings());
		if (!lowFire.get()) shown.remove(drop);
		return shown;
	}
}
