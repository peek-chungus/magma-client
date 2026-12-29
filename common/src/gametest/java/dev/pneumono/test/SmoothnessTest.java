package dev.pneumono.test;

import dev.pneumono.client.InputDelay;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.core.Module;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.MixinEnvironment;

/** Measures the age of the mouse reading with the feature off and on, checks that turning still works, and lets the game wait for a screen. */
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
			context.runOnClient(mc -> {
				mc.options.framerateLimit().set(260);
				mc.options.enableVsync().set(false);
			});
			double off = 0, on = 0, longer = 0;
			for (int round = 0; round < 3; round++) {
				off += measure(context, false) / 3;
				double frame = context.computeOnClient(mc -> MouseAge.frame());
				on += measure(context, true) / 3;
				longer = context.computeOnClient(mc -> MouseAge.frame()) / frame;
				PneumonoClient.LOGGER.info(String.format("Frames take %.1f ms, and %.2f times as long with the newest mouse reading", frame, longer));
			}
			PneumonoClient.LOGGER.info(String.format("Mouse reading is %.2f ms old when drawing starts, normally %.2f ms", on, off));
			if (!(on < off)) throw new AssertionError("the mouse reading is not newer: " + off + " -> " + on);
			// The test machines have a graphics card made of software, whose driver lets the game wait for every picture
			if (longer > 1.25) throw new AssertionError("the game waits before it reads the mouse, and frames take " + longer + " times as long");

			turn(context, false); // The game ignores the first movement after it grabs the mouse.
			float normal = turn(context, false), smooth = turn(context, true);
			boolean focused = context.computeOnClient(mc -> mc.isWindowActive());
			PneumonoClient.LOGGER.info("The same mouse movement turns {} degrees normally and {} with the feature (window focused: {})", normal, smooth, focused);
			if (focused && normal == 0) throw new AssertionError("the test could not turn the player");
			if (Math.abs(normal - smooth) > 1e-3) throw new AssertionError("mouse movement was lost or counted twice");
			context.takeScreenshot("6-smoothness");
			// With OpenGL, nobody tells when pictures are shown.
			if (!PneumonoClient.MINECRAFT.contains("1.21.11") || FabricLoader.getInstance().isModLoaded("vulkanmod")) waitForScreen(context);
		}
		for (Module m : Modules.ALL) m.enabled.reset();
	}

	/** With VSync, the game must wait before it reads the mouse, so that no finished picture stands in line. */
	private static void waitForScreen(ClientGameTestContext context) {
		boolean vsync = context.computeOnClient(mc -> mc.options.enableVsync().get());
		context.runOnClient(mc -> {
			Modules.LOW_LATENCY.enabled.set(true);
			mc.options.enableVsync().set(true);
		});
		context.waitTicks(5);
		MadeUpScreen screen = new MadeUpScreen();
		context.runOnClient(mc -> InputDelay.screen(screen));
		try {
			String plan;
			double age, mouse;
			int tries = 0;
			do {
				// It learns for some seconds, and then shortens the line slowly. If too many frames were late, it leaves them alone for a while
				context.waitFor(mc -> InputDelay.describe().startsWith("on"), 600);
				context.waitTicks(80);
				context.runOnClient(mc -> {
					screen.age();
					MouseAge.take();
				});
				context.waitTicks(30);
				plan = context.computeOnClient(mc -> InputDelay.describe());
				age = context.computeOnClient(mc -> screen.age());
				mouse = context.computeOnClient(mc -> MouseAge.take());
				PneumonoClient.LOGGER.info(String.format("A made-up screen shows mouse movement after %.1f ms. The reading is %.2f ms old when drawing starts. %s", age, mouse, plan));
				// With a picture in line it is almost 200. On a busy test machine some frames take long, and it sets time aside for the next ones for some seconds
			} while (!(plan.startsWith("on") && age < 120) && ++tries < 4);
			if (!(age < 120)) throw new AssertionError("finished pictures stand in line, so the mouse movement on the screen is " + age + " ms old: " + plan);
			if (!(mouse < 10)) throw new AssertionError("the game waits after it read the mouse, for " + mouse + " ms");
		} finally {
			context.runOnClient(mc -> {
				InputDelay.screen(null);
				mc.options.enableVsync().set(vsync);
			});
		}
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
