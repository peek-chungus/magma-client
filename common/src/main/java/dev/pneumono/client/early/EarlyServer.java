package dev.pneumono.client.early;

import com.mojang.authlib.GameProfile;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.mixin.MinecraftServerAccess;
import dev.pneumono.client.platform.EarlyServerBase;
import dev.pneumono.client.platform.GameData;
import net.minecraft.CrashReport;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.server.WorldStem;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.Util;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.WorldData;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

/**
 * The game's own singleplayer server, started before the player pressed Create. Until they do, it only makes the world: it
 * does not tick, so no time passes, and it does not save. After that, every method here does what the game's own does.
 */
public final class EarlyServer extends EarlyServerBase {
	/** How long the chunks around spawn stay loaded after the player joined. By then the player keeps them loaded. */
	private static final int RELEASE_AFTER_TICKS = 200;
	/** Nothing depends on these ticks being on time, so a computer that can't keep up still gets this much done in each. */
	private static final long AT_LEAST_NANOS = 20_000_000L;
	private static final long LOOK_EVERY_NANOS = 2_000_000L;
	/** The game gives up on a login after looking at it 600 times, once per tick. */
	private static final int MAX_LOGIN_LOOKS = 300;

	private record Request(LevelStorageSource.LevelStorageAccess folder, WorldData world, LevelLoadListener listener) {}

	/** Gets the server out of whatever it is waiting for, because nobody wants the world anymore. */
	public static final class Unwanted extends Error {
		private Unwanted() {
			super("Nobody wants this world anymore", null, false, false);
		}
	}

	private final EarlyWorldThread thread;
	private final EarlyFolder folder;
	private final LoadRelay progress;
	private final int radius;
	private SpawnChunks spawnChunks;
	private int ticksWithPlayer;
	private int loginLooks;
	private boolean stopping;
	private boolean started;
	private volatile Request request;
	private volatile boolean asked;
	private volatile boolean taken;

	EarlyServer(EarlyWorldThread thread, EarlyFolder folder, PackRepository packs, WorldStem world, GameRules rules, int radius) {
		this(thread, folder, packs, world, rules, radius, new LoadRelay());
	}

	private EarlyServer(EarlyWorldThread thread, EarlyFolder folder, PackRepository packs, WorldStem world, GameRules rules, int radius, LoadRelay progress) {
		super(thread, Minecraft.getInstance(), folder.access(), packs, world, rules, progress);
		this.thread = thread;
		this.folder = folder;
		this.progress = progress;
		this.radius = radius;
	}

	void serve() {
		runServer();
	}

	void throwAway() {
		thread.throwAway();
	}

	/** Called on the render thread, in place of starting a new server. */
	void takeOver(LevelStorageSource.LevelStorageAccess folder, WorldData world, LevelLoadListener listener) {
		request = new Request(folder, world, listener);
	}

	/** The game first asks this when its loading screen is up, so that is when the server starts being the player's. */
	@Override
	public boolean isReady() {
		if (request != null && !asked) {
			asked = true;
			LockSupport.unpark(thread);
		}
		return taken && super.isReady();
	}

	/** The server thread comes by here often, also while it waits for a chunk. */
	public void checkpoint() {
		if (taken || stopping) return;
		if (thread.unwanted()) throw new Unwanted();
		if (asked) becomePlayers();
	}

	private void becomePlayers() {
		long start = System.nanoTime();
		try {
			folder.moveTo(request.folder.getLevelDirectory().path());
		} catch (IOException e) {
			throw new RuntimeException("Could not move the world into " + request.folder.getLevelId(), e);
		}
		((MinecraftServerAccess) (Object) this).pneumono$setStorageSource(request.folder);
		GameData.copySettings(request.world, getWorldData());
		// Data packs that the player added but left off came into the world's folder with it.
		if (getWorldData().getDataConfiguration().dataPacks().getDisabled().stream().anyMatch(pack -> pack.startsWith("file/"))) getPackRepository().reload();
		GameProfile host = getSingleplayerProfile();
		String name = getWorldData().getLevelName();
		setMotd(host != null ? host.name() + " - " + name : name);
		progress.connect(request.listener);
		// The same as for the game's own server thread. Before this, the world was less important than the rest of the game.
		if (Runtime.getRuntime().availableProcessors() > 4) thread.setPriority(8);
		taken = true;
		if (started) saveWithoutWaiting();
		PneumonoClient.LOGGER.info("Early world: taken over with {} chunks ready, in {} ms", spawnChunks == null ? 0 : spawnChunks.ready(), (System.nanoTime() - start) / 1_000_000);
	}

	@Override
	public boolean initServer() {
		long start = System.nanoTime();
		try {
			super.initServer();
		} catch (Unwanted unwanted) {
			return true;
		}
		started = true;
		spawnChunks = new SpawnChunks(overworld().getChunkSource(), getWorldData().overworldData().getRespawnData().pos(), radius);
		PneumonoClient.LOGGER.info("Early world: spawn point found in {} ms", (System.nanoTime() - start) / 1_000_000);
		return true;
	}

	@Override
	public void tickServer(BooleanSupplier haveTime) {
		if (!taken) {
			if (thread.unwanted()) halt(false);
			return;
		}
		super.tickServer(haveTime);
		if (spawnChunks == null) return;
		if (getPlayerList().getPlayerCount() == 0) {
			spawnChunks.load(SpawnChunks.FEW);
		} else if (++ticksWithPlayer > RELEASE_AFTER_TICKS) {
			spawnChunks.release();
			spawnChunks = null;
		}
	}

	@Override
	public void waitUntilNextTick() {
		if (taken || stopping) {
			// The tick that sends the player the first chunks comes at once, and the one after it as late as usual.
			if (stopping || !letPlayerIn()) super.waitUntilNextTick();
			return;
		}
		long end = Math.max(getNextTickTime(), Util.getNanos() + AT_LEAST_NANOS);
		try {
			do {
				checkpoint();
				if (pollTask()) continue;
				if (spawnChunks != null) spawnChunks.load(thread.justInCase() ? 0 : SpawnChunks.MANY);
				// Chunks that are ready and everything else that wants something from this thread wakes it up.
				if (!pollTask()) LockSupport.parkNanos("waiting for chunks", end - Util.getNanos());
			} while (!taken && Util.getNanos() < end);
		} catch (Unwanted unwanted) {
			// The next tick stops the server.
		}
	}

	/**
	 * While a player joins, their game and the server take turns about ten times. The game's own server answers once per
	 * tick, so most of that time is spent waiting. This answers right away until the next tick. Returns whether the player
	 * joined just now.
	 */
	private boolean letPlayerIn() {
		long lastLook = 0;
		while (getPlayerList().getPlayerCount() == 0 && Util.getNanos() < getNextTickTime()) {
			if (Util.getNanos() - lastLook >= LOOK_EVERY_NANOS) {
				packetProcessor().processQueuedPackets();
				if (getPlayerList().getPlayerCount() > 0) return true;
				if (!loggingIn() || loginLooks++ < MAX_LOGIN_LOOKS) getConnection().tick();
				lastLook = Util.getNanos();
			}
			if (!pollTask()) LockSupport.parkNanos("waiting for the player", LOOK_EVERY_NANOS);
		}
		return false;
	}

	private boolean loggingIn() {
		List<Connection> connections = getConnection().getConnections();
		synchronized (connections) {
			return connections.stream().anyMatch(connection -> connection.getPacketListener() instanceof ServerLoginPacketListenerImpl);
		}
	}

	/** The game leaves chunks alone while its server is late. This one may be late all the time, and chunks are all it has to do. */
	@Override
	protected boolean shouldRunAllTasks() {
		return !taken || super.shouldRunAllTasks();
	}

	@Override
	public boolean saveEverything(boolean silent, boolean flush, boolean force) {
		return !taken || super.saveEverything(silent, flush, force);
	}

	@Override
	public boolean saveAllChunks(boolean silent, boolean flush, boolean force) {
		return !taken || super.saveAllChunks(silent, flush, force);
	}

	@Override
	public void stopServer() {
		stopping = true;
		super.stopServer();
	}

	@Override
	public void onServerCrash(CrashReport report) {
		if (thread.crashed()) super.onServerCrash(report);
	}

	@Override
	public Path getServerDirectory() {
		// Once the player waits for this world, a crash is reported as usual.
		return taken || folder == null || thread.chosen() ? super.getServerDirectory() : folder.path();
	}

	@Override
	public boolean isTickTimeLoggingEnabled() {
		return taken && super.isTickTimeLoggingEnabled();
	}
}
