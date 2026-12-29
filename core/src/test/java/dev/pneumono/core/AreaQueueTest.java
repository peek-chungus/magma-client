package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AreaQueueTest {
	private final Deque<Runnable> started = new ArrayDeque<>();
	private final List<String> log = new ArrayList<>();
	private final AreaQueue queue = new AreaQueue();

	private CompletableFuture<String> add(String name, int x, int z, int reach) {
		return queue.elsewhere(x, z, reach, started::add, () -> {
			log.add(name);
			return name;
		});
	}

	@Test
	void jobsFarApartRunAtTheSameTime() {
		add("a", 0, 0, 1);
		add("b", 3, 0, 1);
		add("c", 0, -3, 1);
		assertEquals(3, started.size());
	}

	@Test
	void jobsThatTouchWaitForEachOther() {
		add("a", 0, 0, 1);
		add("b", 2, 2, 1);
		// Lies in both squares
		add("c", 1, 1, 0);
		assertEquals(1, started.size());
		started.poll().run();
		assertEquals(List.of("a"), log);
		assertEquals(1, started.size());
		started.poll().run();
		started.poll().run();
		assertEquals(List.of("a", "b", "c"), log);
	}

	@Test
	void allThatWaitedForOneJobStartTogether() {
		add("a", 0, 0, 1);
		add("b", 2, 2, 1);
		// In the square of the first one, but next to the one of the second
		add("c", 1, 0, 0);
		assertEquals(1, started.size());
		started.poll().run();
		assertEquals(2, started.size());
	}

	@Test
	void aRowOfNeighboursIsNotOneLongQueue() {
		for (int x = 0; x < 9; x++) add("" + x, x, 0, 1);
		assertEquals(3, started.size());
		while (!started.isEmpty()) started.poll().run();
		assertEquals("036147258", String.join("", log));
	}

	@Test
	void runsOnThisThreadIfItCan() {
		assertTrue(queue.here(0, 0, 1, started::add, () -> log.add("a")).isDone());
		add("b", 0, 0, 1);
		CompletableFuture<Boolean> later = queue.here(0, 0, 0, started::add, () -> log.add("c"));
		assertFalse(later.isDone());
		started.poll().run();
		started.poll().run();
		assertTrue(later.isDone());
		assertEquals(List.of("a", "b", "c"), log);
	}

	@Test
	void theSquareIsFreeBeforeTheResultIsKnown() {
		CompletableFuture<Void> next = add("a", 0, 0, 1).thenAccept(done -> assertTrue(queue.here(0, 0, 1, started::add, () -> log.add("b")).isDone()));
		started.poll().run();
		next.join();
		assertEquals(List.of("a", "b"), log);
	}

	@Test
	void aFailureDoesNotHoldUpTheOthers() {
		CompletableFuture<Object> broken = queue.elsewhere(0, 0, 1, started::add, () -> {
			throw new IllegalStateException("no");
		});
		add("b", 0, 0, 1);
		started.poll().run();
		assertThrows(RuntimeException.class, broken::join);
		started.poll().run();
		assertEquals(List.of("b"), log);
	}

	@Test
	void anExecutorThatIsClosedDoesNotHoldUpTheOthers() {
		CompletableFuture<Object> refused = queue.elsewhere(0, 0, 1, job -> {
			throw new RejectedExecutionException();
		}, () -> null);
		assertThrows(RuntimeException.class, refused::join);
		add("b", 0, 0, 1);
		started.poll().run();
		assertEquals(List.of("b"), log);
	}

	@Test
	void onceItIsClosedNothingStartsAnyMore() {
		CompletableFuture<String> handedOver = add("a", 0, 0, 1), waiting = add("b", 0, 0, 1);
		queue.close();
		CompletableFuture<String> late = add("c", 9, 9, 1);
		started.poll().run();
		assertTrue(started.isEmpty());
		assertTrue(log.isEmpty());
		assertFalse(handedOver.isDone() || waiting.isDone() || late.isDone());
	}

	/** Many jobs on real threads. Each one counts up in all the squares it covers, which goes wrong if two of them are in one square at a time. */
	@Test
	void everythingAtOnce() throws InterruptedException {
		int size = 24;
		int[][] world = new int[size][size];
		int[][] expected = new int[size][size];
		boolean[][] taken = new boolean[size][size];
		AtomicInteger together = new AtomicInteger();
		Random random = new Random(1);
		List<CompletableFuture<Object>> all = new ArrayList<>();
		ExecutorService threads = Executors.newFixedThreadPool(8);
		try {
			for (int n = 1; n <= 10_000; n++) {
				// About as many as the game ever has waiting
				if (n % 400 == 0) CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).join();
				int reach = random.nextInt(2), x = 1 + random.nextInt(size - 2), z = 1 + random.nextInt(size - 2);
				for (int i = x - reach; i <= x + reach; i++) for (int j = z - reach; j <= z + reach; j++) expected[i][j]++;
				all.add(queue.elsewhere(x, z, reach, threads, () -> {
					for (int i = x - reach; i <= x + reach; i++) {
						for (int j = z - reach; j <= z + reach; j++) {
							if (taken[i][j]) together.incrementAndGet();
							taken[i][j] = true;
							world[i][j]++;
						}
					}
					for (int i = x - reach; i <= x + reach; i++) for (int j = z - reach; j <= z + reach; j++) taken[i][j] = false;
					return null;
				}));
			}
			CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).join();
		} finally {
			threads.shutdown();
			assertTrue(threads.awaitTermination(10, TimeUnit.SECONDS));
		}
		for (int i = 0; i < size; i++) for (int j = 0; j < size; j++) assertEquals(expected[i][j], world[i][j]);
		assertEquals(0, together.get());
		assertTrue(queue.isEmpty());
	}
}
