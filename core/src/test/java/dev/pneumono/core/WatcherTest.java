package dev.pneumono.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(20)
class WatcherTest {
	private final Semaphore happens = new Semaphore(0), waits = new Semaphore(0);
	private final List<String> told = new CopyOnWriteArrayList<>();
	private volatile boolean fails;
	private final Watcher watcher = new Watcher("test", (id, thing) -> {
		waits.release();
		happens.acquireUninterruptibly();
		return !fails;
	}, (id, time) -> told.add(id + (Math.abs(System.nanoTime() - time) < 10_000_000_000L ? "" : " at a wrong time")));

	private void untilTold(int count) throws InterruptedException {
		while (told.size() < count) Thread.sleep(1);
	}

	@Test
	void tellsOneAfterTheOther() throws InterruptedException {
		for (int i = 1; i <= 3; i++) watcher.watch(i, 100 + i);
		happens.release(3);
		untilTold(3);
		watcher.watch(4, 104);
		happens.release();
		untilTold(4);
		assertEquals(List.of("1", "2", "3", "4"), told);
	}

	@Test
	void saysNothingWhenItDidNotHappen() throws InterruptedException {
		fails = true;
		watcher.watch(1, 101);
		waits.acquire();
		happens.release();
		watcher.release(101);
		fails = false;
		watcher.watch(2, 102);
		happens.release();
		untilTold(1);
		assertEquals(List.of("2"), told);
	}

	@Test
	void forgetsWhatIsTooMuch() throws InterruptedException {
		for (int i = 1; i <= 20; i++) watcher.watch(i, 100 + i);
		happens.release(20);
		watcher.release(108);
		untilTold(8);
		watcher.clear();
		assertEquals(8, told.size());
	}

	/** After this the caller destroys the thing, so nobody may wait for it any more. */
	@Test
	void releaseReturnsOnceNobodyWaitsForIt() throws InterruptedException {
		watcher.watch(1, 101);
		watcher.watch(2, 102);
		watcher.release(103);
		waits.acquire();
		Thread later = new Thread(() -> {
			happens.release();
		});
		later.start();
		watcher.release(101);
		assertEquals(List.of("1"), told);
		later.join();
		happens.release();
		watcher.release(102);
		assertEquals(List.of("1", "2"), told);
	}

	@Test
	void clearForgetsWhatIsLeft() throws InterruptedException {
		for (int i = 1; i <= 5; i++) watcher.watch(i, 100 + i);
		waits.acquire();
		new Thread(() -> happens.release()).start();
		watcher.clear();
		assertEquals(0, waits.availablePermits(), "it went on with the next one");
		assertEquals(List.of("1"), told);
		watcher.watch(6, 106);
		happens.release();
		untilTold(2);
		assertTrue(told.contains("6"));
	}
}
