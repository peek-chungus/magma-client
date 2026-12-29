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

	/** The game's own drawing: rows of 9, a third of them below the middle, and a title of 10 above them. */
	@Test void itKnowsWhatItCovers() {
		int[] out = new int[4];
		new SidebarPlace(0, 0, 1).covers(out, 427, 240, 12);
		assertArrayEquals(new int[] {327, 38, 427, 156}, out);
		for (int rows = 1; rows <= 15; rows++) {
			for (float scale : new float[] {0.5F, 0.8F, 1.5F}) {
				SidebarPlace place = SidebarPlace.of(427, 240, rows, scale, 40, 30);
				place.covers(out, 427, 240, rows);
				assertEquals(top(place, 240, rows), out[1], 1);
				assertEquals(bottom(place, 240, rows), out[3], 1);
				assertEquals(427 - 40, out[2], 1);
			}
		}
	}

	@Test void itStopsInTheMiddleOfASmallScreen() {
		assertEquals(-213, SidebarPlace.of(427, 240, 5, 1, 300, 0).x());
	}
}
