package dev.pneumono.client.hud;

import dev.pneumono.client.Clicks;
import dev.pneumono.client.Frames;
import dev.pneumono.core.HudPosition.Anchor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.Entity;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class TextHuds {
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
	private static final String[] DIRECTIONS = {"South +Z", "West -X", "North -Z", "East +X"};

	/** A server says 0 at first. It measures the delay after 15 seconds and tells everyone twice a minute. Below 0 is unknown too. */
	private static final long MEASURED = 60_000_000_000L;
	private static long joined;

	private TextHuds() {}

	public static void joinedServer() {
		joined = System.nanoTime();
	}

	public static List<HudItem> create() {
		return List.of(
				new TextHud("fps", "FPS", "Average FPS, and how low it dips when the game stutters", true, Anchor.START, Anchor.START, 4, 4, List.of("120 FPS (90 low)"), mc -> {
					long low = Math.round(Frames.LOW.get());
					return List.of(low == 0 ? mc.getFps() + " FPS" : mc.getFps() + " FPS (" + low + " low)");
				}),
				new TextHud("cps", "CPS", "Clicks per second: attack, then use", false, Anchor.START, Anchor.START, 4, 21, List.of("0 | 0 CPS"), mc -> {
					long now = System.nanoTime();
					return List.of(Clicks.LEFT.perSecond(now) + " | " + Clicks.RIGHT.perSecond(now) + " CPS");
				}),
				new TextHud("coordinates", "Coordinates", "Where you are and which way you face", false, Anchor.START, Anchor.START, 4, 55, List.of("0 64 0", "North -Z"), mc -> {
					if (mc.player == null || mc.showOnlyReducedInfo()) return List.of();
					// Spectating someone moves the camera along with them, but not always the player's own body.
					Entity eyes = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
					return List.of(eyes.getBlockX() + " " + eyes.getBlockY() + " " + eyes.getBlockZ(),
							DIRECTIONS[Math.floorMod(Math.round(eyes.getViewYRot(1) / 90), 4)]);
				}) {
					/** Some servers forbid coordinates. */
					@Override
					public boolean possible() {
						Minecraft mc = Minecraft.getInstance();
						return mc.player == null || !mc.showOnlyReducedInfo();
					}
				},
				new TextHud("ping", "Ping", "Your delay to the server", false, Anchor.START, Anchor.START, 4, 38, List.of("30 ms"), mc -> {
					if (mc.player == null || mc.hasSingleplayerServer()) return List.of();
					PlayerInfo info = mc.player.connection.getPlayerInfo(mc.player.getUUID());
					if (info == null) return List.of();
					boolean known = info.getLatency() > 0 || info.getLatency() == 0 && System.nanoTime() - joined > MEASURED;
					return List.of((known ? info.getLatency() : "?") + " ms");
				}) {
					@Override
					public boolean possible() {
						return !Minecraft.getInstance().hasSingleplayerServer();
					}
				},
				new TextHud("clock", "Clock", "The time outside the game", false, Anchor.END, Anchor.END, -4, -4, List.of("12:00"),
						mc -> List.of(LocalTime.now().format(CLOCK))),
				new EffectsHud());
	}
}
