package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SidebarPlaceTest {
	/** Top of the title, where the game's own drawing puts it. */
	private static float top(SidebarPlace place, int height, int rows) {
		return place.y() + place.scale() * (height / 2 - rows * 6 - 10);
	}

	private static float bottom(SidebarPlace place, int height, int rows) {
		return place.y() + place.scale() * (height / 2 + rows * 3);
	}

	@Test void everyRowStaysOnScreen() {
		for (int height : new int[] {180, 240, 270, 360}) {
			for (int rows = 1; rows <= 15; rows++) {
				for (float scale : new float[] {0.5F, 0.8F, 1, 1.5F}) {
					for (int down = -100; down <= 100; down += 50) {
						SidebarPlace place = SidebarPlace.of(427, height, rows, scale, 0, down);
						String at = height + " high, " + rows + " rows, scale " + scale + ", down " + down;
						assertTrue(top(place, height, rows) >= -1, at);
						assertTrue(bottom(place, height, rows) <= height + 1, at);
					}
				}
			}
		}
	}

	@Test void nothingMovesWhereThereIsRoom() {
		assertEquals(new SidebarPlace(0, 0, 1), SidebarPlace.of(640, 360, 15, 1, 0, 0));
		assertEquals(new SidebarPlace(128 - 50, 36 + 20, 0.8F), SidebarPlace.of(640, 360, 15, 0.8F, 50, 20));
	}

	@Test void itStopsInTheMiddleOfASmallScreen() {
		assertEquals(-213, SidebarPlace.of(427, 240, 5, 1, 300, 0).x());
	}
}
