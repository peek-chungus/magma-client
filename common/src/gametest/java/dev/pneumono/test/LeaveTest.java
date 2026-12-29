package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.Game;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.impl.client.gametest.context.TestServerContextImpl;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.util.ArrayList;
import java.util.List;

/** When the window is closed while a world is loading, the game waits for the world's server. That has to stop, although no player was in who could leave. */
public final class LeaveTest implements FabricClientGameTest {
	/** In ticks. Making a world takes a while on a slow computer. */
	private static final int TIMEOUT = 1200;

	private final List<String> problems = new ArrayList<>();
	private volatile boolean leaving;
	private MinecraftServer server;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		// The game doesn't tick while it loads a world. In its next tick it has only just asked the server to let the player in.
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			if (!leaving || minecraft.getSingleplayerServer() == null) return;
			server = minecraft.getSingleplayerServer();
			check(minecraft.player == null, "the player was in already, so this tested nothing");
			leaving = false;
			minecraft.disconnectWithProgressScreen();
		});
		try {
			for (boolean fast : new boolean[] {true, false}) {
				Modules.FAST_WORLD_LOAD.enabled.set(fast);
				leave(context, fast);
			}
		} finally {
			server = null;
			Modules.FAST_WORLD_LOAD.enabled.reset();
		}
		if (!problems.isEmpty()) throw new AssertionError(String.join("\n", problems));
	}

	private void leave(ClientGameTestContext context, boolean fast) {
		EarlyWorlds.left(context);
		context.runOnClient(minecraft -> {
			CreateWorldScreen.openFresh(minecraft, () -> Game.setScreen(new TitleScreen()));
			WorldCreationUiState settings = ((CreateWorldScreen) Game.screen()).getUiState();
			settings.setWorldType(new WorldCreationUiState.WorldTypeEntry(settings.getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)));
		});
		leaving = true;
		context.clickScreenButton("selectWorld.create");
		context.waitFor(minecraft -> !leaving, TIMEOUT);
		for (int ticks = 0; ticks < TIMEOUT / 4 && ThreadingImpl.isServerRunning; ticks++) context.waitTick();
		if (ThreadingImpl.isServerRunning) {
			check(false, "the game waits forever for the server of a world that was left while it was loading, with Fast world loading " + (fast ? "on" : "off"));
			new TestServerContextImpl(server).runOnServer(running -> running.halt(false));
		}
		EarlyWorlds.left(context);
		context.setScreen(TitleScreen::new);
	}

	private void check(boolean ok, String problem) {
		if (!ok) problems.add(problem);
	}
}
