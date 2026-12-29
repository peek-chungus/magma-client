package dev.pneumono.client.early;

import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.GameData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldOptions;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.LockSupport;

/** The server thread of a world that is made early. Before it can be that, it loads the game data the world needs. */
final class EarlyWorldThread extends Thread {
	private static final long WAIT_NANOS = 5_000_000L;

	/** What the player picked, copied so that it can be used away from the render thread. */
	record Plan(EarlyWorld.Settings settings, LevelSettings level, WorldOptions options, GameRules rules, int radius) {
		private static final int MAX_RADIUS = 12;

		static Plan of(WorldCreationUiState ui, EarlyWorld.Settings settings) {
			WorldCreationContext context = ui.getSettings();
			GameRules rules = ui.getGameRules().copy(context.dataConfiguration().enabledFeatures());
			int radius = Math.min(Minecraft.getInstance().options.renderDistance().get(), MAX_RADIUS) + 1;
			return new Plan(settings, GameData.levelSettings(ui, rules), context.options(), rules, radius);
		}
	}

	private final Path parent;
	private final GameData.Source source;
	private PreparedData prepared;

	private EarlyWorldThread previous;
	private EarlyFolder folder;
	private GameData data;
	/** The settings the player seems to be happy with, or null while they are changing them. */
	private Plan next;
	/** The settings the world is being made with. */
	private Plan plan;
	private boolean chosen;
	private volatile boolean justInCase;
	private volatile boolean unwanted;
	private volatile boolean failed;
	private volatile EarlyServer server;
	private volatile boolean stopped;

	/** Data that is already there means that the player is still looking at the list of worlds. */
	EarlyWorldThread(Path parent, GameData.Source source, PreparedData prepared, EarlyWorldThread previous) {
		super("Server thread");
		this.parent = parent;
		this.source = source;
		this.prepared = prepared;
		this.previous = previous;
		justInCase = prepared != null;
		// Otherwise it would get that of the render thread, which has the highest, and could slow down the screen.
		setPriority(NORM_PRIORITY);
	}

	/** Whether the player may not even want a new world. Then only what it takes to enter it is made. */
	boolean justInCase() {
		return justInCase;
	}

	void wanted() {
		justInCase = false;
		LockSupport.unpark(this);
	}

	/** Whether this world is still right for these settings, or can still be made with them. */
	synchronized boolean fits(EarlyWorld.Settings wanted) {
		return plan != null ? plan.settings.equals(wanted) : uses(wanted.source());
	}

	boolean uses(GameData.Source source) {
		return this.source.equals(source);
	}

	/**
	 * The player has not touched the settings for a moment, so the world can be made with them. It must not start with the
	 * items and tags of another world whose data was loaded later. Null if they are changing them again.
	 */
	synchronized void settled(Plan plan) {
		if (plan != null) makeCurrent();
		next = plan;
		LockSupport.unpark(this);
	}

	synchronized void makeCurrent() {
		if (data != null) data.makeCurrent();
	}

	/** Whether the server can start now. From here on, no other server can until this thread has ended. */
	private synchronized boolean canStart() {
		if (unwanted || next == null) return false;
		if (previous != null && !previous.ended()) return false;
		previous = null;
		plan = next;
		return true;
	}

	/** The player pressed Create. Returns the server if this is the world they want. A crash is then the game's to handle. */
	EarlyServer choose(Plan wanted) {
		synchronized (this) {
			if (failed || unwanted || data == null || !fits(wanted.settings)) return null;
			if (folder.touched()) {
				failed = true;
				return null;
			}
			if (plan == null) settled(wanted);
			else data.makeCurrent();
			chosen = true;
		}
		Minecraft.getInstance().managedBlock(() -> server != null || !isAlive());
		return server;
	}

	/** The server crashed. Returns whether that should crash the game, as it would have done without us. */
	synchronized boolean crashed() {
		failed = true;
		return chosen;
	}

	/** Whether the player pressed Create for this world. */
	synchronized boolean chosen() {
		return chosen;
	}

	synchronized void throwAway() {
		unwanted = true;
		LockSupport.unpark(this);
	}

	boolean unwanted() {
		return unwanted;
	}

	boolean failed() {
		return failed;
	}

	/** Whether this no longer has a server and will not start one. */
	synchronized boolean ended() {
		return (stopped || !isAlive() || unwanted && plan == null) && (previous == null || previous.ended());
	}

	EarlyFolder folder() {
		return folder;
	}

	private synchronized void loaded(GameData data) {
		this.data = data;
	}

	private Executor whileWanted(Executor executor) {
		return task -> executor.execute(() -> {
			if (!unwanted) task.run();
		});
	}

	@Override
	public void run() {
		try {
			long start = System.nanoTime();
			folder = EarlyFolder.create(parent);
			PackRepository packs = ServerPacksSource.createPackRepository(folder.access());
			// Once nobody wants this world anymore, whatever is left of the loading would only slow down the game. It also ends with
			// replacing the game's item data and tags, and that must not happen once another world took over.
			CompletableFuture<GameData> loading = GameData.load(source, packs, prepared, whileWanted(Util.backgroundExecutor()), whileWanted(Minecraft.getInstance()), this::loaded);
			prepared = null;
			loading.whenComplete((data, error) -> LockSupport.unpark(this));
			while (!loading.isDone()) {
				if (unwanted) return;
				LockSupport.parkNanos("loading game data", WAIT_NANOS);
			}
			loading.join();
			PneumonoClient.LOGGER.info("Early world: game data ready after {} ms", (System.nanoTime() - start) / 1_000_000);
			while (!canStart()) {
				if (unwanted) return;
				LockSupport.parkNanos("waiting for settings", WAIT_NANOS);
			}
			EarlyServer server = new EarlyServer(this, folder, packs, data.stem(plan.level, plan.options), plan.rules, plan.radius);
			this.server = server;
			server.serve();
		} catch (Throwable t) {
			failed = true;
			PneumonoClient.LOGGER.warn("Could not make the world early; it will be made the normal way", t);
		} finally {
			// A thread that has ended may be remembered for a while, and a world is a lot to keep.
			synchronized (this) {
				if (data != null && server == null) data.close();
				data = null;
			}
			server = null;
			stopped = true;
			if (folder != null) folder.close();
		}
	}
}
