package dev.pneumono.client.visual;

import dev.pneumono.client.platform.Game;
import dev.pneumono.core.FogRange;
import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;
import net.minecraft.client.renderer.fog.FogData;

import java.util.List;

/**
 * The fog editor. It only changes the fog of open air: water, lava, powder snow, Blindness and Darkness have their own
 * fog in the game, which stays as it is.
 */
public final class Fog extends Module {
	public final Setting.Num distance = add(new Setting.Num("distance", "Distance (% of normal view)", 75, 10, 300, 5));
	public final Setting.Num start = add(new Setting.Num("start", "Clear area before fog (%)", 25, 0, 95, 5));
	public final Setting.Bool color = add(new Setting.Bool("custom_color", "Custom color", false));
	public final Setting.Num red = add(new Setting.Num("red", "Red", 170, 0, 255, 5));
	public final Setting.Num green = add(new Setting.Num("green", "Green", 200, 0, 255, 5));
	public final Setting.Num blue = add(new Setting.Num("blue", "Blue", 255, 0, 255, 5));
	public final Setting.Bool thinner = add(new Setting.Bool("thinner", "Allow thinner (Nether)", false));

	private long lastApplied = System.nanoTime();

	public Fog() {
		super("fog", "Fog editor", "Changes fog distance and color. Some servers do not allow thinner fog", Category.VISUAL, false);
	}

	/** The color sliders do nothing while the fog has its normal color. */
	@Override
	public List<Setting<?>> shownSettings() {
		if (color.get()) return settings();
		return settings().stream().filter(s -> s != red && s != green && s != blue).toList();
	}

	/** Whether the last half second had fog this module may change, and not that of water or Blindness. */
	public boolean showing() {
		return System.nanoTime() - lastApplied < 500_000_000L;
	}

	/** Boss fog is never thinned. */
	public void apply(FogData fog, float renderDistance) {
		lastApplied = System.nanoTime();
		boolean allowThinner = thinner.get() && !Game.bossFog();
		float normalEnd = fog.environmentalEnd;
		float end = FogRange.end(normalEnd, renderDistance, distance.get(), allowThinner);
		fog.environmentalStart = FogRange.start(fog.environmentalStart, normalEnd, end, start.get(), allowThinner);
		fog.environmentalEnd = end;
		if (end < renderDistance) {
			// Otherwise the sky would show through behind land that the fog hides.
			fog.skyEnd = Math.min(fog.skyEnd, end);
			fog.cloudEnd = Math.min(fog.cloudEnd, end);
		}
	}

	/** One channel of the custom color, from 0 to 1. */
	public float channel(Setting.Num channel, float brightness) {
		return (float) (channel.get() / 255) * brightness;
	}
}
