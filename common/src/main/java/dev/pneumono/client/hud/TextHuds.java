package dev.pneumono.client.hud;

import dev.pneumono.client.Clicks;
import dev.pneumono.core.HudPosition.Anchor;
import dev.pneumono.core.PingEstimate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.entity.Entity;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

public final class TextHuds {
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
	private static final String[] DIRECTIONS = {"Facing south", "Facing west", "Facing north", "Facing east"};

	public static final PingEstimate PING = new PingEstimate();

	private TextHuds() {}

	/** The server told everyone the delay of this player. */
	public static void delayTold(UUID player, int delay) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && player.equals(mc.player.getUUID())) PING.told(delay, listed(mc), System.nanoTime());
	}

	/** What the list of servers measured before the player joined, or 0. */
	private static long listed(Minecraft mc) {
		ServerData server = mc.getCurrentServer();
		return server == null ? 0 : server.ping;
	}

	public static List<HudItem> create() {
		return List.of(
				new FpsHud(),
				new TextHud("cps", "CPS", "Clicks per second: attack, then use", false, Anchor.START, Anchor.START, 4, 38, List.of("0 | 0 CPS"), mc -> {
					long now = System.nanoTime();
					return List.of(Clicks.LEFT.perSecond(now) + " | " + Clicks.RIGHT.perSecond(now) + " CPS");
				}),
				new TextHud("coordinates", "Coordinates", "Where you are and which way you face", false, Anchor.START, Anchor.START, 4, 55, List.of("X 120  Y 64  Z -80", "Facing north"), mc -> {
					if (mc.player == null || mc.showOnlyReducedInfo()) return List.of();
					// Spectating someone moves the camera along with them, but not always the player's own body.
					Entity eyes = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
					return List.of("X " + eyes.getBlockX() + "  Y " + eyes.getBlockY() + "  Z " + eyes.getBlockZ(),
							DIRECTIONS[Math.floorMod(Math.round(eyes.getViewYRot(1) / 90), 4)]);
				}) {
					/** Some servers forbid coordinates. */
					@Override
					public boolean possible() {
						Minecraft mc = Minecraft.getInstance();
						return mc.player == null || !mc.showOnlyReducedInfo();
					}
				},
				new TextHud("ping", "Ping", "Your delay to the server", true, Anchor.START, Anchor.START, 4, 21, List.of("30 ms"), mc -> {
					if (mc.player == null || mc.hasSingleplayerServer()) return List.of();
					if (mc.player.connection.getPlayerInfo(mc.player.getUUID()) == null) return List.of();
					int delay = PING.get(listed(mc), System.nanoTime());
					return List.of((delay < 0 ? "?" : delay) + " ms");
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
