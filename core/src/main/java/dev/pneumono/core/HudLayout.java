package dev.pneumono.core;

import dev.pneumono.core.HudPosition.Anchor;

/**
 * Finds a place for every HUD box. A box the player moved stays put. The others keep clear of each other and of the hotbar in
 * every window size. Each takes the first of a few places with room for the most it can show, so that nothing jumps around
 * while a text gets longer or shorter.
 */
public final class HudLayout {
	/** The free space between two boxes. */
	private static final int GAP = 3;
	private static final int MARGIN = HudPosition.MARGIN;
	/** The game's own parts at the bottom of the screen, in units of its GUI, measured from the middle and the bottom. */
	private static final int HOTBAR = 91;
	private static final int BARS_HEIGHT = 50;
	private static final int OFF_HAND = 120;
	private static final int INDICATOR = 115;
	private static final int SIDES_HEIGHT = 24;
	/** How far a box may climb over its neighbors before it counts as being somewhere else. */
	private static final int CLIMB = 40;
	/** Up to here, a box that is being dragged lines up with another one. */
	private static final int NEIGHBOR = 24;

	/** One box. Sizes are in HUD units and include the box's own scale. */
	public static final class Box {
		private HudPosition position;
		private boolean on;
		private double scale;
		private int width;
		private int height;
		private int fullWidth;
		private int fullHeight;
		private boolean placed;
		private int x;
		private int y;
		private int room;

		/** The full size is the most the box usually takes up. The layout goes by that, whatever the box shows right now. */
		public void set(HudPosition position, boolean on, double scale, int width, int height, int fullWidth, int fullHeight) {
			this.position = position;
			this.on = on;
			this.scale = scale;
			this.width = scaled(width);
			this.height = scaled(height);
			this.fullWidth = scaled(fullWidth);
			this.fullHeight = scaled(fullHeight);
		}

		private int scaled(int size) {
			return (int) Math.ceil(size * scale);
		}

		/** Whether there is something to see. A box that is on keeps its place while it has nothing to show. */
		public boolean shown() {
			return on && width > 0;
		}

		public double scale() { return scale; }
		public int x() { return x; }
		public int y() { return y; }
		public int width() { return width; }
		public int height() { return height; }

		/** How wide the box can get where it is without covering something. */
		public int room() { return room; }
	}

	private final Box[] boxes;
	/** Left, top, right and bottom of everything that has its place. */
	private final int[][] taken;
	private int count;
	private int screenWidth;
	private int screenHeight;
	/** Where the boxes under each other on the left end. */
	private int columnEnd;

	public HudLayout(int boxes) {
		this.boxes = new Box[boxes];
		for (int i = 0; i < boxes; i++) this.boxes[i] = new Box();
		taken = new int[boxes + 2][4];
	}

	public Box box(int index) {
		return boxes[index];
	}

	/**
	 * Places every box. The game's GUI unit is given in HUD units. The off hand has its slot beside the hotbar, and the attack
	 * indicator can be on the other side.
	 */
	public void place(int screenWidth, int screenHeight, float gameUnit, boolean leftHanded, boolean indicator) {
		this.screenWidth = screenWidth;
		this.screenHeight = screenHeight;
		count = 0;
		columnEnd = MARGIN - GAP;
		int middle = screenWidth / 2;
		int hotbar = Math.round(HOTBAR * gameUnit);
		int offHand = Math.round(OFF_HAND * gameUnit);
		int other = indicator ? Math.round(INDICATOR * gameUnit) : hotbar;
		int left = middle - (leftHanded ? other : offHand);
		int right = middle + (leftHanded ? offHand : other);
		take(middle - hotbar, screenHeight - Math.round(BARS_HEIGHT * gameUnit), middle + hotbar, screenHeight);
		take(left, screenHeight - Math.round(SIDES_HEIGHT * gameUnit), right, screenHeight);

		for (Box b : boxes) {
			b.placed = !b.on || !b.position.isDefault();
			if (b.placed) put(b, b.position.x(screenWidth, b.width), b.position.y(screenHeight, b.height), screenWidth);
		}
		for (Box b; (b = next(Anchor.START, Anchor.START)) != null; ) column(b, Math.max(b.position.dy(), columnEnd + GAP));
		for (Box b; (b = next(Anchor.CENTER, Anchor.END)) != null; ) {
			int bottom = screenHeight + b.position.dy();
			if (b.position.dx() > 0) beside(b, right + MARGIN, bottom);
			else if (!climb(b, left - MARGIN, bottom, CLIMB)) elsewhere(b);
		}
		for (Box b; (b = next(Anchor.END, Anchor.END)) != null; ) {
			if (!climb(b, screenWidth + b.position.dx(), screenHeight + b.position.dy(), CLIMB)) elsewhere(b);
		}
		for (Box b; (b = next(Anchor.START, Anchor.END)) != null; ) {
			int edge = b.position.dx() + b.fullWidth;
			if (climb(b, edge, screenHeight + b.position.dy(), screenHeight)) b.x = b.position.dx();
			else asBefore(b);
		}
		for (Box b : boxes) if (!b.placed) asBefore(b);
	}

	/**
	 * Where a box goes sideways when the player drags it to this place. Next to another box, it takes the same left or right
	 * edge as that one, or the usual space beside it, if that is no further away than {@code reach}.
	 */
	public int alongX(Box moved, int x, int y, int reach) {
		int best = x;
		for (Box b : boxes) {
			if (b != moved && b.shown() && near(y, moved.height, b.y, b.height)) best = nearest(x, best, moved.width, b.x, b.width, reach);
		}
		return best;
	}

	/** The same for up and down. */
	public int alongY(Box moved, int x, int y, int reach) {
		int best = y;
		for (Box b : boxes) {
			if (b != moved && b.shown() && near(x, moved.width, b.x, b.width)) best = nearest(y, best, moved.height, b.y, b.height, reach);
		}
		return best;
	}

	private static boolean near(int a, int aSize, int b, int bSize) {
		return a < b + bSize + NEIGHBOR && b < a + aSize + NEIGHBOR;
	}

	private static int nearest(int at, int best, int size, int other, int otherSize, int reach) {
		for (int place : new int[] {other, other + otherSize - size, other + otherSize + GAP, other - size - GAP}) {
			int distance = Math.abs(place - at);
			if (distance <= reach && (best == at || distance < Math.abs(best - at))) best = place;
		}
		return best;
	}

	/** The next box that starts out at these edges, from the edge inwards. */
	private Box next(Anchor h, Anchor v) {
		Box out = null;
		for (Box b : boxes) {
			if (b.placed || b.position.h() != h || b.position.v() != v) continue;
			if (out == null || Math.abs(b.position.dy()) < Math.abs(out.position.dy())) out = b;
		}
		return out;
	}

	/** Under the boxes on the left if it fits there, else over whatever is in the right corner. */
	private void elsewhere(Box b) {
		int y = columnEnd + GAP;
		if (free(MARGIN, y, MARGIN + b.fullWidth, y + b.fullHeight)) column(b, y);
		else if (!climb(b, screenWidth - MARGIN, screenHeight - MARGIN, screenHeight)) asBefore(b);
	}

	private void column(Box b, int y) {
		put(b, MARGIN, y, screenWidth - 2 * MARGIN);
		columnEnd = y + b.fullHeight;
		take(MARGIN, y, MARGIN + b.fullWidth, columnEnd);
	}

	/** To the right of the hotbar, growing away from it. */
	private void beside(Box b, int x, int bottom) {
		put(b, x, bottom - b.height, screenWidth - x);
		take(b.x, bottom - b.fullHeight, b.x + b.fullWidth, bottom);
	}

	/** Goes up from the given corner until nothing is in the way. The box keeps its lower right corner when its size changes. */
	private boolean climb(Box b, int right, int bottom, int most) {
		int left = right - b.fullWidth;
		int lowest = bottom - most;
		for (int[] in; (in = inTheWay(left, bottom - b.fullHeight, right, bottom)) != null; ) bottom = in[1] - GAP;
		if (left < 0 || bottom < lowest || bottom - b.fullHeight < 0) return false;
		put(b, right - b.width, bottom - b.height, right - edgeLeftOf(left, bottom - b.fullHeight, bottom));
		take(left, bottom - b.fullHeight, right, bottom);
		return true;
	}

	/** Where the nearest thing to the left ends. */
	private int edgeLeftOf(int x, int top, int bottom) {
		int edge = MARGIN;
		for (int i = 0; i < count; i++) {
			int[] t = taken[i];
			if (t[2] <= x && t[1] < bottom && top < t[3]) edge = Math.max(edge, t[2] + GAP);
		}
		return edge;
	}

	/** There is no room at all, so the box covers something. */
	private void asBefore(Box b) {
		put(b, b.position.x(screenWidth, b.width), b.position.y(screenHeight, b.height), screenWidth);
	}

	private void put(Box b, int x, int y, int room) {
		b.x = Math.clamp(x, 0, Math.max(0, screenWidth - b.width));
		b.y = Math.clamp(y, 0, Math.max(0, screenHeight - b.height));
		b.room = room;
		b.placed = true;
	}

	private void take(int left, int top, int right, int bottom) {
		int[] t = taken[count++];
		t[0] = left;
		t[1] = top;
		t[2] = right;
		t[3] = bottom;
	}

	private boolean free(int left, int top, int right, int bottom) {
		return left >= 0 && top >= 0 && right <= screenWidth && bottom <= screenHeight && inTheWay(left, top, right, bottom) == null;
	}

	private int[] inTheWay(int left, int top, int right, int bottom) {
		for (int i = 0; i < count; i++) {
			int[] t = taken[i];
			if (left < t[2] + GAP && t[0] < right + GAP && top < t[3] + GAP && t[1] < bottom + GAP) return t;
		}
		return null;
	}
}
