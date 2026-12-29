package dev.pneumono.client.hud;

import dev.pneumono.core.HudPosition.Anchor;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The player's active effects and how long they last. */
public final class EffectsHud extends TextHud {
	/** A long line in English that still fits beside the hotbar in the launcher's small window. Wider ones get shorter there. */
	private static final String WIDE = "Regeneration 2  08:00";
	private static final int LINES = 4;
	private int limit = Integer.MAX_VALUE;

	EffectsHud() {
		super("effects", "Potion timers", "Your active effects and how long they last", false, Anchor.END, Anchor.END, -4, -22,
				List.of("Fire Resistance  06:12", "Regeneration 2  00:18", "Speed 2  01:30", "Strength  01:30"), null);
	}

	@Override
	List<String> content(Minecraft mc) {
		if (mc.player == null || mc.level == null) return List.of();
		List<String> out = new ArrayList<>();
		for (MobEffectInstance effect : mc.player.getActiveEffects()) {
			// Like in the inventory, the first level is not named.
			String level = effect.getAmplifier() == 0 ? "" : " " + (effect.getAmplifier() + 1);
			String time = MobEffectUtil.formatDuration(effect, 1, mc.level.tickRateManager().tickrate()).getString();
			out.add(fit(effect.getEffect().value().getDisplayName().getString(), level, time));
		}
		// The game keeps them in no fixed order, so without this they swap places.
		Collections.sort(out);
		return out;
	}

	/** Without room for the whole line, one space less is often enough. */
	private String fit(String name, String level, String time) {
		String line = name + level + "  " + time, rest = level + " " + time;
		if (width(line) > limit) line = name + rest;
		for (int end = name.length(); end > 0 && width(line) > limit; line = name.substring(0, end) + "..." + rest) end = name.offsetByCodePoints(end, -1);
		return line;
	}

	/** Not the size right now: a fifth potion or a long name must not send the box to another corner. */
	@Override
	public int fullWidth() {
		return width(WIDE);
	}

	@Override
	public int fullHeight() {
		return height(LINES);
	}

	@Override
	public void placed(int room, boolean growsUp) {
		limit = room;
	}
}
