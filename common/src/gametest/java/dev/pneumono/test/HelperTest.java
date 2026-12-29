package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.util.Util;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

/** The threads that make land and read files must come after the one that draws the picture, however many cores this computer has. */
public final class HelperTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		CountDownLatch end = new CountDownLatch(1);
		try {
			context.waitTicks(2);
			int picture = context.computeOnClient(mc -> Thread.currentThread().getPriority());
			Thread late = busyHelper(context, end);
			Map<String, Integer> behind = helpers();
			PneumonoClient.LOGGER.info("Helper test: the picture has priority {}, and the helpers {}", picture, behind);
			for (String kind : List.of("Worker-Main-", "IO-Worker-")) {
				check(behind.keySet().stream().anyMatch(name -> name.startsWith(kind)), "there is no " + kind + ", so this test finds nothing");
			}
			behind.forEach((name, priority) -> check(comesAfter(priority, picture), name + " has priority " + priority + ", and the picture " + picture));

			Modules.FEWER_FREEZES.enabled.set(false);
			context.waitTicks(2);
			check(late.getPriority() == picture, "with the feature off, the thread that the picture's thread made has priority " + late.getPriority() + " and not " + picture);
			Modules.FEWER_FREEZES.enabled.reset();
			context.waitTicks(2);
			check(comesAfter(late.getPriority(), picture), "with the feature on again, it still has priority " + late.getPriority());
		} finally {
			end.countDown();
			Modules.FEWER_FREEZES.enabled.reset();
		}
	}

	/** Gives the threads for files something to do until the game has to make another one, on the picture's thread. That one is as important as the picture in the normal game. */
	private static Thread busyHelper(ClientGameTestContext context, CountDownLatch end) {
		return context.computeOnClient(mc -> {
			Map<String, Integer> known = helpers();
			while (true) {
				CompletableFuture<Thread> helper = new CompletableFuture<>();
				Util.ioPool().execute(() -> {
					helper.complete(Thread.currentThread());
					try {
						end.await();
					} catch (InterruptedException e) {
						throw new IllegalStateException(e);
					}
				});
				if (!known.containsKey(helper.join().getName())) return helper.join();
			}
		});
	}

	private static Map<String, Integer> helpers() {
		Map<String, Integer> helpers = new TreeMap<>();
		for (Thread thread : Thread.getAllStackTraces().keySet()) {
			if (thread.getName().startsWith("Worker-Main-") || thread.getName().startsWith("IO-Worker-")) helpers.put(thread.getName(), thread.getPriority());
		}
		return helpers;
	}

	/** Windows takes Java's priorities two at a time. */
	private static boolean comesAfter(int helper, int picture) {
		return (helper + 1) / 2 < (picture + 1) / 2;
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new AssertionError(message);
	}
}
