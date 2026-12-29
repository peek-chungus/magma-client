package dev.pneumono.core;

import dev.pneumono.core.HudPosition.Anchor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Runs the layout with boxes like the client's in every window size people use, and in thousands they don't. */
class HudLayoutTest {
	/** Name, default place, and the size it usually has and the most it has. */
	private record Kind(String name, Anchor h, Anchor v, int dx, int dy, int width, int height, int fullWidth, int fullHeight) {}

	private static final List<Kind> KINDS = List.of(
			new Kind("fps", Anchor.START, Anchor.START, 4, 4, 92, 14, 92, 14),
			new Kind("cps", Anchor.START, Anchor.START, 4, 21, 52, 14, 58, 14),
			new Kind("coordinates", Anchor.START, Anchor.START, 4, 55, 56, 24, 80, 24),
			new Kind("ping", Anchor.START, Anchor.START, 4, 38, 34, 14, 40, 14),
			new Kind("clock", Anchor.END, Anchor.END, -4, -4, 32, 14, 32, 14),
			new Kind("effects", Anchor.END, Anchor.END, -4, -22, 80, 24, 120, 44),
			new Kind("keystrokes", Anchor.START, Anchor.START, 4, 84, 64, 78, 64, 78),
			new Kind("armor", Anchor.CENTER, Anchor.END, 168, -4, 50, 86, 50, 103),
			new Kind("items", Anchor.CENTER, Anchor.END, -210, -32, 42, 20, 114, 20),
			new Kind("food", Anchor.CENTER, Anchor.END, -210, -4, 74, 14, 112, 24),
			new Kind("sprint", Anchor.START, Anchor.END, 4, -4, 52, 14, 64, 14));
	private static final int ALL = (1 << KINDS.size()) - 1;
	private static final int[][] WINDOWS = {{854, 480}, {1024, 768}, {1280, 720}, {1280, 800}, {1280, 1024}, {1366, 768}, {1440, 900}, {1600, 900}, {1680, 1050},
			{1920, 1017}, {1920, 1080}, {1920, 1200}, {2560, 1080}, {2560, 1377}, {2560, 1440}, {2560, 1600}, {3440, 1440}, {3840, 2160}, {960, 1080}, {720, 1280}};

	private final HudPosition[] positions = KINDS.stream().map(k -> new HudPosition(k.h, k.v, k.dx, k.dy)).toArray(HudPosition[]::new);
	private final double[] scales = new double[KINDS.size()];
	private final HudLayout layout = new HudLayout(KINDS.size());
	private int width;
	private int height;
	private float unit;
	private boolean leftHanded;
	private boolean indicator;

	HudLayoutTest() {
		Arrays.fill(scales, 1);
	}

	private void window(int[] size, int guiScale) {
		int auto = Math.max(1, Math.min(size[0] / 320, size[1] / 240));
		int gui = guiScale == 0 ? auto : Math.min(guiScale, auto);
		float ui = UiScale.of(gui, size[0], size[1]);
		width = UiScale.units((size[0] + gui - 1) / gui, ui);
		height = UiScale.units((size[1] + gui - 1) / gui, ui);
		unit = 1 / ui;
	}

	/** Lays out the boxes whose bit is set, at the size they usually have or at the most they can have. */
	private void place(int on, boolean full) {
		for (int i = 0; i < KINDS.size(); i++) {
			Kind k = KINDS.get(i);
			layout.box(i).set(positions[i], (on >> i & 1) == 1, scales[i], full ? k.fullWidth : k.width, full ? k.fullHeight : k.height, k.fullWidth, k.fullHeight);
		}
		layout.place(width, height, unit, leftHanded, indicator);
	}

	private HudLayout.Box box(String name) {
		for (int i = 0; i < KINDS.size(); i++) if (KINDS.get(i).name.equals(name)) return layout.box(i);
		throw new AssertionError(name);
	}

	/** What covers what, or nothing. */
	private List<String> problems() {
		List<String> out = new ArrayList<>();
		for (int i = 0; i < KINDS.size(); i++) {
			HudLayout.Box a = layout.box(i);
			if (!a.shown()) continue;
			if (a.x() < 0 || a.y() < 0 || a.x() + a.width() > width || a.y() + a.height() > height) out.add(KINDS.get(i).name + " leaves the screen");
			if (hits(a, -91, 91, 50) || hits(a, leftHanded ? 91 : -120, leftHanded ? 120 : -91, 24)) out.add(KINDS.get(i).name + " covers the hotbar");
			if (indicator && hits(a, leftHanded ? -113 : 97, leftHanded ? -95 : 115, 20)) out.add(KINDS.get(i).name + " covers the attack indicator");
			for (int j = 0; j < i; j++) {
				HudLayout.Box b = layout.box(j);
				if (b.shown() && a.x() < b.x() + b.width() && b.x() < a.x() + a.width() && a.y() < b.y() + b.height() && b.y() < a.y() + a.height()) {
					out.add(KINDS.get(i).name + " covers " + KINDS.get(j).name);
				}
			}
		}
		return out;
	}

	/** Whether a box covers a part of the game's own HUD, given in the game's units from the middle of the screen. One unit off is rounding. */
	private boolean hits(HudLayout.Box a, int from, int to, int high) {
		double middle = width / 2.0;
		return a.x() < middle + to * unit - 1 && a.x() + a.width() > middle + from * unit + 1 && a.y() + a.height() > height - high * unit + 1;
	}

	private String where(int on) {
		return width + "x" + height + " units, " + Integer.toBinaryString(on) + ", left-handed " + leftHanded + ", indicator " + indicator;
	}

	@Test void nothingCoversAnythingInAnyUsualWindow() {
		for (int[] size : WINDOWS) {
			for (int gui = 0; gui <= 4; gui++) {
				window(size, gui);
				for (int on = 0; on <= ALL; on++) {
					place(on, true);
					assertEquals(List.of(), problems(), size[0] + "x" + size[1] + " with GUI scale " + gui + ": " + where(on));
				}
			}
		}
	}

	private int bits(String... names) {
		int out = 0;
		for (String name : names) out |= 1 << KINDS.indexOf(KINDS.stream().filter(k -> k.name.equals(name)).findFirst().orElseThrow());
		return out;
	}

	@Test void leftHandedPlayersAndTheHotbarIndicatorGetRoomToo() {
		for (int option = 1; option < 4; option++) {
			leftHanded = (option & 1) == 1;
			indicator = (option & 2) == 2;
			for (int[] size : WINDOWS) {
				window(size, 0);
				for (int on = 0; on <= ALL; on++) {
					place(on, true);
					assertEquals(List.of(), problems(), size[0] + "x" + size[1] + ": " + where(on));
				}
			}
		}
	}

	@Test void aTinyWindowHasRoomForTheUsualBoxes() {
		window(new int[] {640, 480}, 0);
		for (int on : new int[] {bits("fps", "armor", "clock", "effects"), bits("fps", "armor", "effects", "food", "items", "sprint"), bits("fps", "cps", "ping", "keystrokes", "armor", "sprint")}) {
			place(on, true);
			assertEquals(List.of(), problems(), where(on));
		}
	}

	@Test void biggerBoxesPushTheOthersAway() {
		Random random = new Random(7);
		for (int i = 0; i < 20_000; i++) {
			window(new int[] {2560, 1440}, 0);
			for (int k = 0; k < scales.length; k++) scales[k] = 0.5 + random.nextInt(21) * 0.05;
			int on = random.nextInt(ALL + 1);
			place(on, true);
			assertEquals(List.of(), problems(), where(on) + " at " + Arrays.toString(scales));
		}
	}

	/** A longer text or one more potion moves the free edge of its own box, and nothing else. */
	@Test void nothingJumpsWhenABoxShowsMore() {
		for (int[] size : WINDOWS) {
			window(size, 0);
			for (int on = 0; on <= ALL; on++) {
				place(on, false);
				int[][] before = new int[KINDS.size()][];
				for (int i = 0; i < before.length; i++) {
					HudLayout.Box b = layout.box(i);
					before[i] = new int[] {b.x(), b.y(), b.x() + b.width(), b.y() + b.height()};
				}
				place(on, true);
				for (int i = 0; i < before.length; i++) {
					HudLayout.Box b = layout.box(i);
					if (!b.shown()) continue;
					assertTrue(b.x() == before[i][0] || b.x() + b.width() == before[i][2], KINDS.get(i).name + " jumped sideways in " + where(on));
					assertTrue(b.y() == before[i][1] || b.y() + b.height() == before[i][3], KINDS.get(i).name + " jumped up or down in " + where(on));
				}
			}
		}
	}

	@Test void potionTimersStayInTheirCornerNextToTheArmor() {
		for (int[] size : new int[][] {{1280, 720}, {1366, 768}, {1920, 1080}, {2560, 1440}, {3840, 2160}}) {
			window(size, 0);
			for (boolean full : new boolean[] {false, true}) {
				place(ALL, full);
				HudLayout.Box effects = box("effects");
				assertEquals(width - 4, effects.x() + effects.width(), where(ALL));
				assertEquals(height - 22, effects.y() + effects.height(), where(ALL));
				assertTrue(effects.room() >= 120, where(ALL) + ", room " + effects.room());
			}
		}
	}

	@Test void aBoxStaysWhereThePlayerDropsItEvenOnItsDefaultPlace() {
		window(new int[] {640, 480}, 0);
		int on = bits("armor", "clock", "effects");
		place(on, false);
		HudLayout.Box clock = box("clock");
		assertEquals(4, clock.x(), "no room in the corner, so it starts out on the left");
		int x = width - 4 - clock.width(), y = height - 4 - clock.height();
		positions[4].moveTo(x, y, width, height, clock.width(), clock.height(), 4);
		place(on, false);
		assertEquals(x, clock.x());
		assertEquals(y, clock.y());
		positions[4].reset();
		place(on, false);
		assertEquals(4, clock.x());
	}

	/** At 2560x1440: FPS at 4, 4 and 92 by 14 units, CPS right under it. */
	@Test void aDraggedBoxLinesUpWithItsNeighbors() {
		window(new int[] {2560, 1440}, 0);
		place(bits("fps", "cps", "clock"), false);
		HudLayout.Box clock = box("clock");
		assertArrayEquals(new int[] {99, 4}, lineUp(clock, 97, 7), "beside it, on the same line");
		assertArrayEquals(new int[] {99, 4}, lineUp(clock, 102, 1));
		assertArrayEquals(new int[] {64, 21}, lineUp(clock, 62, 23), "the right edge of one, the line of the other");
		assertArrayEquals(new int[] {59, 21}, lineUp(clock, 60, 23), "the closer of two places");
		assertArrayEquals(new int[] {4, 38}, lineUp(clock, 6, 41), "under both");
		assertArrayEquals(new int[] {106, 60}, lineUp(clock, 106, 60), "too far away for either");
		assertArrayEquals(new int[] {300, 6}, lineUp(clock, 300, 6), "far beside it is not next to it");
	}

	private int[] lineUp(HudLayout.Box box, int x, int y) {
		int lined = layout.alongX(box, x, y, 4);
		return new int[] {lined, layout.alongY(box, lined, y, 4)};
	}
}
