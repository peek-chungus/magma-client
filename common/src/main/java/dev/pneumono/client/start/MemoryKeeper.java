package dev.pneumono.client.start;

import com.sun.management.HotSpotDiagnosticMXBean;
import com.sun.management.OperatingSystemMXBean;
import com.sun.management.VMOption;
import dev.pneumono.core.MemoryLimit;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

/**
 * "Less memory": tells Java again and again how much memory the game needs right now, see {@link MemoryLimit}. It is only a wish. When the
 * game suddenly needs more, Java takes more without stopping the game, up to what the launcher allows. Only Java's ZGC, which our packs
 * use, listens to this. It hands memory back to the computer after it wasn't used for a while (ZUncommitDelay).
 */
public final class MemoryKeeper {
	private static final String OPTION = "SoftMaxHeapSize";
	private static final long MB = 1 << 20, LOOK_NANOS = 250_000_000;
	/** Until Java has cleaned up for the first time, nobody knows how much the game keeps. */
	private static final long FIRST = 1024 * MB;
	private static final int SECONDS_BETWEEN = 3;
	private static volatile boolean wanted;
	private static volatile long limit;
	private static Thread thread;

	private MemoryKeeper() {}

	/** Called in every tick, and before that when the game starts. */
	public static void set(boolean on) {
		if (on == wanted) return;
		wanted = on;
		if (thread == null) thread = Thread.ofPlatform().daemon().name("pneumono memory").priority(Thread.NORM_PRIORITY).start(MemoryKeeper::keep);
		else LockSupport.unpark(thread);
	}

	/** For tests: what Java was told last, in bytes, or 0 if it decides alone. */
	public static long limit() {
		return limit;
	}

	private static void keep() {
		try {
			List<GarbageCollectorMXBean> cleaners = ManagementFactory.getGarbageCollectorMXBeans().stream()
					.filter(cleaner -> cleaner.getName().startsWith("ZGC") && cleaner.getName().endsWith("Cycles")).toList();
			HotSpotDiagnosticMXBean java = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
			// A player who has set this option knows better
			if (cleaners.isEmpty() || java == null || java.getVMOption(OPTION).getOrigin() == VMOption.Origin.VM_CREATION) return;
			String before = java.getVMOption(OPTION).getValue();
			while (true) {
				while (!wanted) LockSupport.park();
				follow(java, cleaners);
				java.setVMOption(OPTION, before);
				limit = 0;
			}
		} catch (RuntimeException | LinkageError e) {
			EarlyStart.LOGGER.warn("Less memory: this Java can't be told how much to use", e);
		}
	}

	private static void follow(HotSpotDiagnosticMXBean java, List<GarbageCollectorMXBean> cleaners) {
		Runtime runtime = Runtime.getRuntime();
		MemoryLimit limits = new MemoryLimit(FIRST, runtime.maxMemory(), SECONDS_BETWEEN, room());
		long times = times(cleaners), last = System.nanoTime();
		while (wanted) {
			long now = System.nanoTime(), nowTimes = times(cleaners);
			long next = limits.next(runtime.totalMemory() - runtime.freeMemory(), nowTimes != times, (now - last) / 1e9);
			// Small changes make no difference
			if (Math.abs(next - limit) > limit / 50) java.setVMOption(OPTION, Long.toString(limit = next));
			times = nowTimes;
			last = now;
			LockSupport.parkNanos(LOOK_NANOS);
		}
	}

	private static long times(List<GarbageCollectorMXBean> cleaners) {
		long times = 0;
		for (GarbageCollectorMXBean cleaner : cleaners) times += cleaner.getCollectionCount();
		return times;
	}

	/**
	 * Room for things that the game throws away. The more there is, the less often Java has to clean up. Many far teleports in a row on
	 * 1.21.11 had about 40% more stutters with 512 MB and 15% more with 1 GB, so only computers with little memory get less.
	 */
	private static long room() {
		long computer = ManagementFactory.getOperatingSystemMXBean() instanceof OperatingSystemMXBean system ? system.getTotalMemorySize() : 0;
		return Math.clamp(computer / 16, 512 * MB, 1024 * MB);
	}
}
