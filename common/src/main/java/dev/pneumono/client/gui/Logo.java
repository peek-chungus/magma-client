package dev.pneumono.client.gui;

/** The client's logo, a volcano with lava running down. It keeps its colors in every theme. Its lines are in icons.txt. */
final class Logo {
	private static final int ROCK = 0xFFFFF1E6, ROCK_SHADE = 0xFFE3CDC6;
	/** For a bright background. */
	private static final int DARK_ROCK = 0xFF5F5058, DARK_ROCK_SHADE = 0xFF493C44;
	private static final int LAVA = 0xFFFFBE4C, LAVA_LOW = 0xFFFF3014, LAVA_SHADE = 0xFFF58D38, LAVA_SHADE_LOW = 0xFFF53E19, HOT = 0xFFFFF0B8;

	private Logo() {}

	/** In a square with sides of this size. The volcano is nearly as wide as that, and a little lower. */
	static void draw(Paint paint, float x, float y, float size, boolean onBright) {
		int rock = onBright ? DARK_ROCK : ROCK, shade = onBright ? DARK_ROCK_SHADE : ROCK_SHADE;
		paint.icon("logo_rock", x, y, size, rock, rock, shade, shade);
		paint.icon("logo_lava", x, y, size, LAVA, LAVA_LOW, LAVA_SHADE, LAVA_SHADE_LOW);
		float unit = size / 24, wide = 4.8F * unit, high = 1.25F * unit;
		paint.round(x + 12 * unit - wide / 2, y + 4.56F * unit - high / 2, wide, high, high / 2, HOT);
	}
}
