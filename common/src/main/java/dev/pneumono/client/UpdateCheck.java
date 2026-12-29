package dev.pneumono.client;

import dev.pneumono.client.platform.Game;
import dev.pneumono.core.PackNote;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Path;

/** The Prism packs update themselves before the game starts. This looks for a new version while it runs, see {@link PackNote}. */
final class UpdateCheck {
	/** Only the packs that update themselves set this. */
	private static final String PACK = System.getProperty("pneumono.pack");
	private static final int WAIT_TICKS = 200;

	private static int ticks;

	private UpdateCheck() {}

	/** If a new version of the client crashes before this is through, there is no note. Then the next start looks for an update itself. */
	static void tick() {
		if (PACK == null || ticks > WAIT_TICKS || Game.loading() || ticks++ < WAIT_TICKS) return;
		Path game = FabricLoader.getInstance().getGameDir();
		Thread.ofPlatform().daemon().priority(Thread.MIN_PRIORITY).name("pneumono update check").start(() -> {
			try {
				PackNote.write(game, PACK);
			} catch (IOException | RuntimeException e) {
				PneumonoClient.LOGGER.info("The next start looks for updates itself, because of {}", e.toString());
			}
		});
	}
}
