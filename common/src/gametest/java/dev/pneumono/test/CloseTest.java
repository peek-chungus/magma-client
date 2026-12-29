package dev.pneumono.test;

import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.Game;
import dev.pneumono.client.platform.Pipelines;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;

/**
 * Has to be the last test. When it returns, the game closes, and at that time it is loading its resources and another thread makes
 * pipelines from them. If one of them uses something that is gone already, Java itself crashes and the whole run fails.
 */
public final class CloseTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		context.runOnClient(Minecraft::reloadResourcePacks);
		context.waitTick();
		context.waitFor(mc -> makingPipelines() || !Game.loading() && Pipelines.done(), 1200);
		PneumonoClient.LOGGER.info("The game closes while {}", makingPipelines() ? "pipelines are being made" : "nothing is being made");
	}

	private static boolean makingPipelines() {
		return Thread.getAllStackTraces().keySet().stream().anyMatch(thread -> thread.getName().startsWith("pneumono") && thread.getName().endsWith("pipelines"));
	}
}
