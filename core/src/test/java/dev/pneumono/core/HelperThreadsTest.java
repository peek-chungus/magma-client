package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HelperThreadsTest {
	private final HelperThreads helpers = new HelperThreads();

	@Test
	void leavesThreadsAloneUntilAsked() {
		assertEquals(10, helper(10).getPriority());
		assertEquals(7, helper(7).getPriority());
	}

	@Test
	void helpersComeAfterThePicture() {
		Thread same = helper(10), early = helper(5), low = helper(2);
		helpers.comeAfter(10);
		assertEquals(5, same.getPriority(), "never above the priority that most threads have");
		assertEquals(5, early.getPriority());
		assertEquals(2, low.getPriority(), "never higher than before");
		assertEquals(5, helper(10).getPriority(), "made later");
	}

	@Test
	void alsoWhereThePictureIsNotSpecial() {
		// The game only gives the picture a higher priority on computers with more than four cores.
		Thread helper = helper(5);
		helpers.comeAfter(5);
		assertEquals(4, helper.getPriority());
	}

	@Test
	void alwaysLowerForWindows() {
		// It takes Java's priorities two at a time.
		Thread helper = helper(10);
		for (int picture = 3; picture <= 10; picture++) {
			helpers.comeAfter(picture);
			int behind = (helper.getPriority() + 1) / 2;
			assertTrue(behind < (picture + 1) / 2, helper.getPriority() + " does not come after " + picture);
		}
		helpers.comeAfter(1);
		assertEquals(1, helper.getPriority(), "there is nothing below the lowest");
	}

	@Test
	void everyHelperGetsItsOwnPriorityBack() {
		Thread same = helper(10), early = helper(5);
		helpers.comeAfter(5);
		Thread late = helper(8);
		helpers.release();
		assertEquals(10, same.getPriority());
		assertEquals(5, early.getPriority());
		assertEquals(8, late.getPriority());
	}

	private Thread helper(int priority) {
		Thread thread = new Thread(() -> {});
		thread.setPriority(priority);
		return helpers.add(thread);
	}
}
