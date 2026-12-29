package dev.pneumono.client;

import java.util.concurrent.Executor;

/**
 * Something the game has to do on its main thread before it is done loading its resources. When the player leaves a server, or is
 * thrown out, the game forgets all work that waits for that thread. BlockableEventLoopMixin keeps these, because the loading screen
 * would wait for them forever.
 */
public record ReloadStep(Runnable step) implements Runnable {
	/** Hands everything on to the game as such a step. */
	public static Executor on(Executor game) {
		return step -> game.execute(new ReloadStep(step));
	}

	@Override
	public void run() {
		step.run();
	}
}
