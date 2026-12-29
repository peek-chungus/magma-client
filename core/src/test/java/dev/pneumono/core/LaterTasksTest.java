package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.*;

class LaterTasksTest {
	private final Queue<Runnable> executor = new ArrayDeque<>();
	private final List<Integer> done = new ArrayList<>();
	private final LaterTasks tasks = new LaterTasks(executor::add);

	private void add(int count) {
		for (int i = 0; i < count; i++) {
			int number = done.size() + executor.size() + i;
			tasks.execute(() -> done.add(number));
		}
	}

	@Test void waitsUntilSomethingNeedsIt() {
		add(3);
		assertEquals(0, executor.size());
		tasks.needed();
		assertEquals(3, executor.size());
		tasks.needed();
		assertEquals(3, executor.size());
		executor.forEach(Runnable::run);
		assertEquals(List.of(0, 1, 2), done);
	}

	@Test void doesNotKeepWhatComesAfterThat() {
		tasks.needed();
		add(1);
		assertEquals(1, executor.size());
	}

	@Test void takesOneAtATimeWhenNothingWaits() {
		add(3);
		tasks.start();
		for (int i = 1; i <= 3; i++) {
			assertEquals(1, executor.size());
			executor.remove().run();
			assertEquals(i, done.size());
		}
		assertEquals(0, executor.size());
	}

	@Test void hurriesUpInTheMiddle() {
		add(4);
		tasks.start();
		executor.remove().run();
		tasks.needed();
		assertEquals(3, executor.size());
		while (!executor.isEmpty()) executor.remove().run();
		assertEquals(4, done.size());
	}
}
