package dev.pneumono.core;

/** Waits for one thing after the other on a thread of its own, and tells when each of them happened. For calls that block. */
public final class Watcher {
	/** Blocks until it happened. Returns false if it didn't after a while, which should be short, because the game may have to wait for that. */
	public interface Wait {
		boolean happened(long id, long thing);
	}

	public interface Listener {
		void happened(long id, long time);
	}

	private static final int SIZE = 8;

	private final String name;
	private final Wait wait;
	private final Listener listener;
	private final long[] ids = new long[SIZE];
	private final long[] things = new long[SIZE];
	private int first;
	private int count;
	private boolean waiting;
	private boolean started;

	public Watcher(String name, Wait wait, Listener listener) {
		this.name = name;
		this.wait = wait;
		this.listener = listener;
	}

	/** Watches one more thing. Does nothing if too many are waiting already. */
	public synchronized void watch(long id, long thing) {
		if (count == SIZE) return;
		int i = (first + count++) % SIZE;
		ids[i] = id;
		things[i] = thing;
		if (!started) {
			started = true;
			Thread thread = new Thread(this::run, name);
			thread.setDaemon(true);
			// Being late would make the times wrong
			thread.setPriority(Thread.MAX_PRIORITY);
			thread.start();
		}
		notifyAll();
	}

	/** Returns once nothing waits for this any more. Nobody may reset or destroy something while a thread waits for it. */
	public synchronized void release(long thing) {
		while (uses(thing)) pause();
	}

	/** Forgets everything, and returns once nothing is waited for. */
	public synchronized void clear() {
		// The first one may be waited for right now
		count = waiting ? 1 : 0;
		while (waiting) pause();
	}

	private boolean uses(long thing) {
		for (int i = 0; i < count; i++) {
			if (things[(first + i) % SIZE] == thing) return true;
		}
		return false;
	}

	private void pause() {
		try {
			wait();
		} catch (InterruptedException e) {
			// The game's thread must not go on, and nothing here wants to stop it
		}
	}

	private void run() {
		while (true) {
			long id, thing;
			synchronized (this) {
				while (count == 0) pause();
				id = ids[first];
				thing = things[first];
				waiting = true;
			}
			boolean happened = wait.happened(id, thing);
			long now = System.nanoTime();
			if (happened) listener.happened(id, now);
			synchronized (this) {
				waiting = false;
				first = (first + 1) % SIZE;
				count--;
				notifyAll();
			}
		}
	}
}
