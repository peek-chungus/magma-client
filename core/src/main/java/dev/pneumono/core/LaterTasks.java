package dev.pneumono.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.Executor;

/** Work that nothing waits for yet. All of it starts once something does. Until then it can be done one piece after the other, which leaves the other cores free. */
public final class LaterTasks implements Executor {
	private final Executor executor;
	private final Queue<Runnable> waiting = new ArrayDeque<>();
	private volatile boolean needed;

	public LaterTasks(Executor executor) {
		this.executor = executor;
	}

	@Override
	public void execute(Runnable task) {
		synchronized (waiting) {
			if (!needed) {
				waiting.add(task);
				return;
			}
		}
		executor.execute(task);
	}

	/** Something waits for the result. */
	public void needed() {
		if (needed) return;
		List<Runnable> now;
		synchronized (waiting) {
			needed = true;
			now = new ArrayList<>(waiting);
			waiting.clear();
		}
		now.forEach(executor::execute);
	}

	/** There is time for it now. */
	public void start() {
		Runnable next;
		synchronized (waiting) {
			next = waiting.poll();
		}
		if (next == null) return;
		executor.execute(() -> {
			next.run();
			start();
		});
	}
}
