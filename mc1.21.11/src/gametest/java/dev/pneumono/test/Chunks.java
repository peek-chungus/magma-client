package dev.pneumono.test;

import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** The test API's chunk waits moved between Minecraft versions. */
import net.minecraft.client.Minecraft;

final class Chunks {
	private Chunks() {}

	static void waitFor(TestSingleplayerContext world) {
		world.getClientWorld().waitForChunksRender();
	}

	static void waitFor(TestServerConnection connection) {
		connection.getClientWorld().waitForChunksRender();
	}

	/** Draws the whole world from scratch, like F3 and A. */
	static void redraw() {
		Minecraft.getInstance().levelRenderer.allChanged();
	}
}
