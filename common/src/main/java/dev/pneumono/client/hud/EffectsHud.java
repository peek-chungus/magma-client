package dev.pneumono.client.hud;

import dev.pneumono.core.HudPosition.Anchor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The player's active effects and how long they last. */
public final class EffectsHud extends TextHud {
	/** One of the widest lines of the game in English. Wider ones get a shorter name where there is no room for them. */
	private static final String WIDE = "Water Breathing  08:00";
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
			out.add(fit(mc.font, effect.getEffect().value().getDisplayName().getString(), level + "  " + time));
		}
		// The game keeps them in no fixed order, so without this they swap places.
		Collections.sort(out);
		return out;
	}

	private String fit(Font font, String name, String rest) {
		if (font.width(name + rest) + 6 <= limit) return name + rest;
		return font.plainSubstrByWidth(name, limit - 6 - font.width("..." + rest)) + "..." + rest;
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
