package dev.pneumono.test;

import com.sun.management.HotSpotDiagnosticMXBean;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.start.MemoryKeeper;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import java.lang.management.ManagementFactory;

/** "Less memory" sets a limit while it is on, and gives Java back its own one when it is switched off. Other cleaners than ZGC don't listen to it. */
public final class MemoryTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (PneumonoClient.BASELINE) return;
		boolean zgc = ManagementFactory.getGarbageCollectorMXBeans().stream().anyMatch(cleaner -> cleaner.getName().startsWith("ZGC"));
		long most = Runtime.getRuntime().maxMemory();
		check(zgc == (MemoryKeeper.limit() > 0), "With" + (zgc ? "" : "out") + " ZGC, the limit is " + MemoryKeeper.limit());
		if (!zgc) return;
		check(MemoryKeeper.limit() == option() && option() <= most, "The limit is " + MemoryKeeper.limit() + ", and Java says " + option());
		context.runOnClient(mc -> Modules.LESS_MEMORY.enabled.set(false));
		context.waitFor(mc -> MemoryKeeper.limit() == 0);
		check(option() == most, "Switched off, Java still has a limit of " + option());
		context.runOnClient(mc -> Modules.LESS_MEMORY.enabled.reset());
		context.waitFor(mc -> MemoryKeeper.limit() > 0 && MemoryKeeper.limit() == option());
	}

	private static long option() {
		return Long.parseLong(ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class).getVMOption("SoftMaxHeapSize").getValue());
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
