package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.core.Module;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.spongepowered.asm.mixin.MixinEnvironment;

/** Measures the age of the mouse reading with the feature off and on, and checks that turning still works. */
public final class SmoothnessTest implements FabricClientGameTest {
	private static final int TICKS = 60;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		// Applies every mixin, including the ones for code that only runs on Windows.
		MixinEnvironment.getCurrentEnvironment().audit();
		for (Module m : Modules.ALL) m.enabled.set(false);
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false)
				.adjustSettings(s -> s.setSeed("8675309")).create()) {
			Chunks.waitFor(world);
			// Without a limit, so the time spent waiting for it does not count as delay.
			context.runOnClient(mc -> mc.options.framerateLimit().set(260));
			double off = 0, on = 0;
			for (int round = 0; round < 3; round++) {
				off += measure(context, false) / 3;
				on += measure(context, true) / 3;
			}
			PneumonoClient.LOGGER.info(String.format("Mouse reading is %.2f ms old when drawing starts, normally %.2f ms", on, off));
			if (!(on < off)) throw new AssertionError("the mouse reading is not newer: " + off + " -> " + on);

			turn(context, false); // The game ignores the first movement after it grabs the mouse.
			float normal = turn(context, false), smooth = turn(context, true);
			boolean focused = context.computeOnClient(mc -> mc.isWindowActive());
			PneumonoClient.LOGGER.info("The same mouse movement turns {} degrees normally and {} with the feature (window focused: {})", normal, smooth, focused);
			if (focused && normal == 0) throw new AssertionError("the test could not turn the player");
			if (Math.abs(normal - smooth) > 1e-3) throw new AssertionError("mouse movement was lost or counted twice");
			context.takeScreenshot("6-smoothness");
		}
		for (Module m : Modules.ALL) m.enabled.reset();
	}

	private static double measure(ClientGameTestContext context, boolean on) {
		context.runOnClient(mc -> {
			Modules.LOW_LATENCY.enabled.set(on);
			Modules.SMOOTH_MOTION.enabled.set(on);
		});
		context.waitTicks(5);
		context.runOnClient(mc -> MouseAge.take());
		context.waitTicks(TICKS);
		return context.computeOnClient(mc -> MouseAge.take());
	}

	private static float turn(ClientGameTestContext context, boolean on) {
		context.runOnClient(mc -> Modules.LOW_LATENCY.enabled.set(on));
		float before = context.computeOnClient(mc -> mc.player.getYRot());
		for (int i = 0; i < 10; i++) {
			context.getInput().moveCursor(20, 0);
			context.waitTick();
		}
		context.waitTick();
		return context.computeOnClient(mc -> mc.player.getYRot()) - before;
	}
}
