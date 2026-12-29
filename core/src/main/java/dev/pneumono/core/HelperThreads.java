package dev.pneumono.core;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The threads of the game that make land, load resources and read files. Java gives a new thread the priority of the one that
 * makes it, so most of them end up as important as the thread that draws the picture. Once they keep all cores busy, the picture
 * has to wait until one of them takes a break. Here they come after it. Windows holds to that, Linux doesn't look at priorities.
 */
public final class HelperThreads {
	public static final HelperThreads OF_THE_GAME = new HelperThreads();

	/** Each one with the priority that Java gave it. Those that have ended are forgotten. */
	private final Map<Thread, Integer> helpers = new WeakHashMap<>();
	private int most = Thread.MAX_PRIORITY;

	/** For a thread that was just made. */
	public synchronized <T extends Thread> T add(T helper) {
		int given = helper.getPriority();
		helpers.put(helper, given);
		helper.setPriority(Math.min(given, most));
		return helper;
	}

	/** Puts them behind a thread with this priority, also those that are made later. To Windows, 1 and 2 are the same, 3 and 4, and so on. */
	public void comeAfter(int priority) {
		limit(Math.clamp((priority - 1) / 2 * 2, Thread.MIN_PRIORITY, Thread.NORM_PRIORITY));
	}

	/** Gives each one back what it had. */
	public void release() {
		limit(Thread.MAX_PRIORITY);
	}

	private synchronized void limit(int priority) {
		if (priority == most) return;
		most = priority;
		helpers.forEach((helper, given) -> helper.setPriority(Math.min(given, most)));
	}
}
