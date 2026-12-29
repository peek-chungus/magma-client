package dev.pneumono.client.early;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.SectionPos;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

/**
 * While a player joins their own world, their game and the server take turns about ten times. The game's server answers once
 * per tick, so most of that time is spent waiting. This one answers right away until the player is in. Everything after that
 * is as usual, also for friends who join later.
 */
public final class QuickJoin {
	private static final long LOOK_EVERY_NANOS = 2_000_000L;
	/** The game gives up on a login after looking at it 600 times, once per tick. */
	private static final int MAX_LOGIN_LOOKS = 300;
	/** As far around the player as the game wants the world to be there before it lets them in. */
	private static final int RADIUS = PrepareSpawnTask.PREPARE_CHUNK_RADIUS;

	private int loginLooks;
	private boolean worldLoaded;
	private boolean joined;
	/** Asks for the chunks around the place where the player left. The game forgets that after a second. */
	private Runnable askForChunks = () -> {};

	/**
	 * The server has loaded the world and is about to start ticking. The game only asks for the chunks around the player when they
	 * are halfway in. This asks now, so that some of them are there by then.
	 */
	public void worldLoaded(IntegratedServer server) {
		worldLoaded = true;
		GameProfile host = server.getSingleplayerProfile();
		// A world that is made early is new, so nobody has left it anywhere yet.
		if (host == null || server instanceof EarlyServer) return;
		server.getPlayerList().loadPlayerData(new NameAndId(host))
				.flatMap(saved -> TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), saved).read(ServerPlayer.SavedPosition.MAP_CODEC))
				.ifPresent(place -> {
					ServerLevel level = place.dimension().map(server::getLevel).orElse(null);
					if (level == null || place.position().isEmpty()) return;
					Vec3 at = place.position().get();
					ChunkPos chunk = new ChunkPos(SectionPos.posToSectionCoord(at.x), SectionPos.posToSectionCoord(at.z));
					askForChunks = () -> level.getChunkSource().addTicketWithRadius(TicketType.PLAYER_SPAWN, chunk, RADIUS);
					askForChunks.run();
				});
	}

	/** Does the waiting until the next tick. Returns whether that tick should come right now. */
	public boolean letPlayerIn(IntegratedServer server, BooleanSupplier otherTask) {
		// The server also waits like this for chunks that are always loaded, while it loads the world, and for the last chunks to be saved
		// when it stops. It has to work on them in that time.
		if (!worldLoaded || joined || !server.isRunning() || server.isStopped()) return false;
		// The player can only knock once the server is through with this.
		if (!server.isReady()) return true;
		askForChunks.run();
		// The game says 10 to the player at first, and corrects that in its first tick with them. Their game then starts all over with
		// drawing the world, just when the first chunks are there.
		int viewDistance = Math.max(2, Minecraft.getInstance().options.renderDistance().get());
		if (server.getPlayerList().getViewDistance() != viewDistance) server.getPlayerList().setViewDistance(viewDistance);
		long lastLook = 0;
		while (server.getPlayerList().getPlayerCount() == 0) {
			long now = Util.getNanos();
			if (now >= server.getNextTickTime()) return false;
			if (now - lastLook >= LOOK_EVERY_NANOS) {
				server.packetProcessor().processQueuedPackets();
				if (server.getPlayerList().getPlayerCount() > 0) break;
				if (!loggingIn(server) || loginLooks++ < MAX_LOGIN_LOOKS) server.getConnection().tick();
				lastLook = Util.getNanos();
			}
			if (!otherTask.getAsBoolean()) LockSupport.parkNanos("waiting for the player", LOOK_EVERY_NANOS);
		}
		joined = true;
		// The next tick sends the player the first chunks.
		return true;
	}

	private static boolean loggingIn(MinecraftServer server) {
		List<Connection> connections = server.getConnection().getConnections();
		synchronized (connections) {
			return connections.stream().anyMatch(connection -> connection.getPacketListener() instanceof ServerLoginPacketListenerImpl);
		}
	}
}
