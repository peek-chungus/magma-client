package dev.pneumono.client.gui;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.core.Theme;

import java.util.Arrays;

/**
 * A pixel-art volcano breathing out silica dust, which is what the client's name is about. It is all drawn from code. The
 * still parts are worked out once per window size and theme, so a frame only moves the dust and the lava.
 */
public final class VolcanoBackground {
	/** One background for every screen, so the dust does not jump when moving between menus. */
	public static final VolcanoBackground SHARED = new VolcanoBackground();

	private static final int CELL = 2;
	private static final int PUFFS = 22;
	private static final int MOTES = 48;
	private static final int STREAMS = 3;
	private static final double STILL = 40;

	/** Rectangles as x1, y1, x2, y2, color. */
	private static final class Rects {
		private int[] data = new int[2048];
		private int size;

		void add(int x1, int y1, int x2, int y2, int color) {
			if (x2 <= x1 || y2 <= y1) return;
			if (size + 5 > data.length) data = Arrays.copyOf(data, data.length * 2);
			data[size++] = x1 * CELL;
			data[size++] = y1 * CELL;
			data[size++] = x2 * CELL;
			data[size++] = y2 * CELL;
			data[size++] = color;
		}

		void draw(Draw draw) {
			for (int i = 0; i < size; i += 5) draw.fill(data[i], data[i + 1], data[i + 2], data[i + 3], data[i + 4]);
		}
	}

	private final long start = System.nanoTime();
	private final Rects behind = new Rects();
	private final Rects front = new Rects();
	private final Rects lava = new Rects();
	private Theme theme;
	private int screenWidth;
	private int screenHeight;
	private int width;
	private int height;
	private int peakX;
	private int peakY;

	private VolcanoBackground() {}

	public void draw(Draw draw, boolean moving) {
		if (theme != Theme.current() || screenWidth != draw.screenWidth() || screenHeight != draw.screenHeight()) build(draw.screenWidth(), draw.screenHeight());
		double time = moving ? STILL + (System.nanoTime() - start) / 1e9 : STILL;
		behind.draw(draw);
		drawPlume(draw, time);
		front.draw(draw);
		drawLava(draw, time);
		drawMotes(draw, time);
	}

	private void build(int newWidth, int newHeight) {
		theme = Theme.current();
		screenWidth = newWidth;
		screenHeight = newHeight;
		width = (newWidth + CELL - 1) / CELL;
		height = (newHeight + CELL - 1) / CELL;
		peakX = (int) (width * 0.71);
		peakY = (int) (height * 0.44);
		behind.size = front.size = lava.size = 0;
		buildSky();
		buildVolcano();
		buildLava();
		hills(front, height * 0.10, 0.05, 71, theme.ground);
	}

	private void buildSky() {
		int bands = 18;
		for (int i = 0; i < bands; i++) {
			behind.add(0, height * i / bands, width, height * (i + 1) / bands, theme.sky(i / (bands - 1.0)));
		}
		for (int i = 0; i < width * height / 260; i++) {
			int x = (int) (hash(i, 1) * width);
			int y = (int) (hash(i, 2) * hash(i, 3) * height * 0.6);
			behind.add(x, y, x + 1, y + 1, Theme.alpha(theme.moon, 40 + (int) (hash(i, 4) * 130)));
		}
		double moon = height * 0.085;
		disc(behind, (int) (width * 0.9), (int) (height * 0.27), moon * 1.5, Theme.alpha(theme.moon, 28));
		disc(behind, (int) (width * 0.9), (int) (height * 0.27), moon, theme.moon);
		for (int i = 12; i >= 1; i--) disc(behind, peakX, peakY, height * 0.022 * i, Theme.alpha(theme.lavaCool, 10));
		hills(behind, height * 0.27, 0.035, 13, Theme.mix(theme.ridge, theme.horizon, 0.35));
		hills(behind, height * 0.20, 0.05, 29, theme.ridge);
	}

	private int craterHalf() {
		return Math.max(5, height / 15);
	}

	/** Half the width of the volcano at a row: steep at the top and spreading out at the foot. */
	private double half(int row) {
		double t = (row - peakY) / (double) (height - peakY);
		return craterHalf() + (Math.min(width * 0.44, height * 0.95) - craterHalf()) * (0.35 * t + 0.65 * t * t);
	}

	private void buildVolcano() {
		for (int y = peakY; y < height; y++) {
			int left = (int) (peakX - half(y) - noise(y * 0.3, 5) * 3);
			int right = (int) (peakX + half(y) + noise(y * 0.3, 6) * 3);
			int middle = (int) (peakX + half(y) * 0.12 + (noise(y * 0.22, 7) - 0.5) * half(y) * 0.5);
			front.add(left, y, middle, y + 1, theme.rockShade);
			front.add(middle, y, right, y + 1, theme.rockLit);
			// Loose rock: short streaks of the neighboring shade.
			for (int i = 0; i < 4; i++) {
				if (hash(y, 20 + i) > 0.55) continue;
				int x = left + 2 + (int) (hash(y, 30 + i) * (right - left - 8));
				int length = 1 + (int) (hash(y, 40 + i) * 5);
				boolean shaded = x < middle;
				front.add(x, y, Math.min(x + length, shaded ? middle : right), y + 1, Theme.mix(shaded ? theme.rockShade : theme.rockLit, shaded ? theme.rockLit : theme.rockShade, 0.45));
			}
			double glow = 1 - (y - peakY) / (height * 0.09);
			if (glow > 0) front.add(left, y, right, y + 1, Theme.alpha(theme.lavaCool, (int) (glow * 110)));
		}
		int crater = craterHalf();
		front.add(peakX - crater + 1, peakY, peakX + crater - 1, peakY + 1, theme.lavaHot);
		front.add(peakX - crater + 2, peakY + 1, peakX + crater - 2, peakY + 2, theme.lavaCool);
	}

	/** Lava keeps its row's distance from the crater, 0 to 255, in place of a color. */
	private void buildLava() {
		double[] offsets = {-0.55, 0.1, 0.62};
		double[] lengths = {0.42, 0.8, 0.55};
		for (int s = 0; s < STREAMS; s++) {
			int rows = (int) ((height - peakY) * lengths[s]);
			for (int r = 0; r < rows; r++) {
				int y = peakY + 1 + r;
				double t = r / (double) rows;
				int x = (int) (peakX + offsets[s] * half(y) * (1 - 0.25 * t) + (noise(r * 0.16, 50 + s) - 0.5) * 7 * Math.min(1, t * 4));
				int w = t < 0.25 ? 3 : t < 0.7 ? 2 : 1;
				lava.add(x, y, x + w, y + 1, (int) (t * 255));
			}
		}
	}

	private void drawLava(Draw draw, double time) {
		int[] d = lava.data;
		for (int i = 0; i < lava.size; i += 5) {
			double pulse = 0.5 + 0.5 * Math.sin(time * 1.6 - d[i + 1] * 0.11);
			double cool = Math.clamp(d[i + 4] / 255.0 + 0.45 * pulse - 0.1, 0.0, 1.0);
			draw.fill(d[i], d[i + 1], d[i + 2], d[i + 3], Theme.mix(theme.lavaHot, theme.lavaCool, cool));
		}
	}

	/** Puffs rise from the crater and drift away from the menu. All the shaded sides go first, so the cloud reads as one. */
	private void drawPlume(Draw draw, double time) {
		double cycle = time / 26;
		for (int pass = 0; pass < 2; pass++) {
			for (int i = 0; i < PUFFS; i++) {
				double turn = cycle + i / (double) PUFFS;
				double age = turn - Math.floor(turn);
				double radius = craterHalf() * (0.65 + 2.1 * age) * (0.8 + 0.4 * hash(i, 60)) * Math.min(1, (1 - age) * 7);
				double x = peakX + width * 0.2 * age * age + (hash(i, 61) - 0.5) * craterHalf() * (0.8 + 4 * age);
				double y = peakY + craterHalf() * 0.5 - Math.pow(age, 0.85) * peakY * 1.15;
				if (pass == 0) {
					puff(draw, x, y, radius, theme.dustShade);
				} else {
					double hot = Math.max(0, 1 - age * 5);
					puff(draw, x + radius * 0.2, y - radius * 0.22, radius * 0.72, Theme.mix(theme.dustLit, theme.lavaCool, hot * 0.75));
				}
			}
		}
	}

	private static void puff(Draw draw, double x, double y, double radius, int color) {
		int cx = (int) Math.round(x);
		int cy = (int) Math.round(y);
		int r = (int) radius;
		for (int row = -r; row <= r; row++) {
			int half = (int) Math.round(Math.sqrt(radius * radius - row * row));
			draw.fill((cx - half) * CELL, (cy + row) * CELL, (cx + half) * CELL, (cy + row + 1) * CELL, color);
		}
	}

	private void drawMotes(Draw draw, double time) {
		for (int i = 0; i < MOTES; i++) {
			double speed = 0.4 + hash(i, 80);
			double x = wrap(hash(i, 81) + time * 0.006 * speed) * width;
			double y = wrap(hash(i, 82) + time * 0.011 * speed + 0.01 * Math.sin(time * 0.6 + i)) * height;
			int px = (int) x * CELL;
			int py = (int) y * CELL;
			double glint = 0.5 + 0.5 * Math.sin(time * (0.7 + speed) + i * 2.4);
			draw.fill(px, py, px + CELL, py + CELL, Theme.alpha(i % 6 == 0 ? theme.lavaHot : theme.moon, 40 + (int) (glint * 120)));
		}
	}

	private void hills(Rects out, double top, double detail, int seed, int color) {
		int from = 0;
		int last = -1;
		for (int x = 0; x <= width; x++) {
			int h = x == width ? -1 : height - (int) (top * (0.6 + 0.55 * noise(x * detail, seed) + 0.18 * noise(x * detail * 5, seed + 1)));
			if (h == last) continue;
			if (last >= 0) out.add(from, last, x, height, color);
			from = x;
			last = h;
		}
	}

	private static void disc(Rects out, int cx, int cy, double radius, int color) {
		int r = (int) radius;
		for (int row = -r; row <= r; row++) {
			int half = (int) Math.round(Math.sqrt(radius * radius - row * row));
			out.add(cx - half, cy + row, cx + half, cy + row + 1, color);
		}
	}

	private static double wrap(double v) {
		return v - Math.floor(v);
	}

	/** A repeatable random number from 0 to 1. */
	private static double hash(int a, int b) {
		int h = a * 374761393 + b * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65536.0;
	}

	/** Smooth repeatable noise from 0 to 1. */
	private static double noise(double x, int seed) {
		int i = (int) Math.floor(x);
		double t = x - i;
		t = t * t * (3 - 2 * t);
		return hash(i, seed) * (1 - t) + hash(i + 1, seed) * t;
	}
}
