package dev.pneumono.core;

/** Where the resized sidebar goes. The middle of the right edge stays where it is, unless that would push rows off the screen. */
public record SidebarPlace(int x, int y, float scale) {
	private static final int ROW = 9;
	private static final int TITLE = 10;
	/** What a usual sidebar covers of the right side. The real width changes all the time, and nothing should jump for that. */
	private static final int WIDTH = 100;

	/** @param rows how many the sidebar has under its title. The game puts a third of them below the middle of the screen */
	public static SidebarPlace of(int width, int height, int rows, float scale, int left, int down) {
		float fitting = Math.min(scale, (float) height / (rows * ROW + TITLE));
		float middle = height / 2F;
		float top = middle - fitting * (rows * ROW * 2 / 3F + TITLE) + down;
		float bottom = middle + fitting * rows * ROW / 3 + down;
		float inside = top < 0 ? -top : Math.min(0, Math.max(height - bottom, -top));
		// Half the screen is as far left as it goes, because past that the names leave a small screen.
		return new SidebarPlace(Math.round(width * (1 - fitting)) - Math.min(left, width / 2), Math.round(middle * (1 - fitting) + down + inside), fitting);
	}

	/** Left, top, right and bottom of a sidebar that is drawn here. */
	public void covers(int[] out, int width, int height, int rows) {
		int bottom = height / 2 + rows * ROW / 3;
		out[0] = Math.round(x + (width - WIDTH) * scale);
		out[1] = Math.round(y + (bottom - rows * ROW - TITLE) * scale);
		out[2] = Math.round(x + width * scale);
		out[3] = Math.round(y + bottom * scale);
	}
}
