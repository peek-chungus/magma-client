package dev.pneumono.client.hud;

import dev.pneumono.client.Clicks;
import dev.pneumono.client.Frames;
import dev.pneumono.core.FrameStats;
import dev.pneumono.core.HudPosition.Anchor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class TextHuds {
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
	private static final String[] DIRECTIONS = {"South +Z", "West -X", "North -Z", "East +X"};

	private TextHuds() {}

	public static List<HudItem> create() {
		return List.of(
				new TextHud("fps", "FPS", "Average FPS, and how low it dips when the game stutters", true, Anchor.START, Anchor.START, 4, 4, List.of("120 FPS (90 low)"), mc -> {
					FrameStats.Summary s = Frames.RECENT.summarize();
					return List.of(String.format(Locale.ROOT, "%d FPS (%.0f low)", mc.getFps(), s.onePercentLow()));
				}),
				new TextHud("cps", "CPS", "Clicks per second, left and right", false, Anchor.START, Anchor.START, 4, 21, List.of("0 | 0 CPS"), mc -> {
					long now = System.nanoTime();
					return List.of(Clicks.LEFT.perSecond(now) + " | " + Clicks.RIGHT.perSecond(now) + " CPS");
				}),
				new TextHud("coordinates", "Coordinates", "Where you are and which way you face", false, Anchor.START, Anchor.START, 4, 55, List.of("0 64 0", "North -Z"), mc -> {
					if (mc.player == null || mc.showOnlyReducedInfo()) return List.of();
					return List.of(mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ(),
							DIRECTIONS[Math.floorMod(Math.round(mc.player.getYRot() / 90), 4)]);
				}),
				new TextHud("ping", "Ping", "Your delay to the server", false, Anchor.START, Anchor.START, 4, 38, List.of("30 ms"), mc -> {
					if (mc.player == null || mc.hasSingleplayerServer()) return List.of();
					PlayerInfo info = mc.player.connection.getPlayerInfo(mc.player.getUUID());
					return info == null ? List.of() : List.of(info.getLatency() + " ms");
				}),
				new TextHud("clock", "Clock", "The time outside the game", false, Anchor.END, Anchor.END, -4, -4, List.of("12:00"),
						mc -> List.of(LocalTime.now().format(CLOCK))),
				new TextHud("effects", "Potion timers", "Your active effects and how long they last", false, Anchor.END, Anchor.END, -4, -22, List.of("Speed 2  1:30"), mc -> {
					if (mc.player == null || mc.level == null) return List.of();
					List<String> out = new ArrayList<>();
					for (MobEffectInstance effect : mc.player.getActiveEffects()) {
						out.add(effect.getEffect().value().getDisplayName().getString() + " " + (effect.getAmplifier() + 1) + "  "
								+ MobEffectUtil.formatDuration(effect, 1, mc.level.tickRateManager().tickrate()).getString());
					}
					// The game keeps them in no fixed order, so without this they swap places.
					Collections.sort(out);
					return out;
				}));
	}
}
