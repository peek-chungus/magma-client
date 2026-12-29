package dev.pneumono.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Lets several threads change a world at the same time. Every job works in a square. Jobs whose squares touch never run at the same
 * time, and each one sees everything that the ones before it did. Which of them goes first is open: whoever has room starts, so that
 * a row of neighbours does not end up as one long queue.
 */
public final class AreaQueue {
	private final List<Job<?>> running = new ArrayList<>();
	/** In the order in which they came. All of these touch one that is running. */
	private final List<Job<?>> waiting = new ArrayList<>();
	private volatile boolean closed;

	/**
	 * Runs the work on this very thread if nothing else is going on in its square, or later with the executor. The square reaches
	 * this far from its middle in all directions.
	 */
	public <T> CompletableFuture<T> here(int x, int z, int reach, Executor later, Supplier<T> work) {
		Job<T> job = new Job<>(x, z, reach, later, work);
		if (add(job)) run(job);
		return job.result;
	}

	/** Runs the work with the executor, as soon as nothing else is going on in its square. */
	public <T> CompletableFuture<T> elsewhere(int x, int z, int reach, Executor where, Supplier<T> work) {
		Job<T> job = new Job<>(x, z, reach, where, work);
		if (add(job)) start(job);
		return job.result;
	}

	/** Whether there is nothing left to do. */
	public boolean isEmpty() {
		synchronized (running) {
			return running.isEmpty();
		}
	}

	/** Drops everything that has not started yet. Nobody ever hears from those jobs again, just like when the game closes one of its executors. */
	public void close() {
		synchronized (running) {
			closed = true;
			waiting.clear();
		}
	}

	/** Whether it can start right away. */
	private boolean add(Job<?> job) {
		synchronized (running) {
			if (closed) return false;
			boolean room = hasRoom(job);
			(room ? running : waiting).add(job);
			return room;
		}
	}

	private void start(Job<?> job) {
		try {
			job.executor.execute(() -> run(job));
		} catch (RuntimeException e) {
			// The game is closing and the executor takes nothing any more.
			end(job);
			job.result.completeExceptionally(e);
		}
	}

	private <T> void run(Job<T> job) {
		if (closed) return;
		T done = null;
		Throwable failure = null;
		try {
			done = job.work.get();
		} catch (Throwable e) {
			failure = e;
		}
		// First make room for the others, because whoever waits for this result may want to go on in the same square.
		end(job);
		if (failure == null) job.result.complete(done);
		else job.result.completeExceptionally(failure);
	}

	private void end(Job<?> job) {
		List<Job<?>> next = new ArrayList<>();
		synchronized (running) {
			running.remove(job);
			for (Iterator<Job<?>> all = waiting.iterator(); all.hasNext(); ) {
				Job<?> other = all.next();
				if (!other.touches(job) || !hasRoom(other)) continue;
				all.remove();
				running.add(other);
				next.add(other);
			}
		}
		next.forEach(this::start);
	}

	private boolean hasRoom(Job<?> job) {
		for (Job<?> other : running) if (other.touches(job)) return false;
		return true;
	}

	private static final class Job<T> {
		final int x;
		final int z;
		final int reach;
		final Executor executor;
		final Supplier<T> work;
		final CompletableFuture<T> result = new CompletableFuture<>();

		Job(int x, int z, int reach, Executor executor, Supplier<T> work) {
			this.x = x;
			this.z = z;
			this.reach = reach;
			this.executor = executor;
			this.work = work;
		}

		boolean touches(Job<?> other) {
			int far = reach + other.reach;
			return Math.abs(x - other.x) <= far && Math.abs(z - other.z) <= far;
		}
	}
}
