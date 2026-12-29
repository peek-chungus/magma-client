// The volcano from the client's title screen, so the launcher and the game look like one thing. A port of VolcanoBackground.java:
// one pixel of the canvas is one of its cells, and the browser makes them big. Only the dust and the lava move.
const PUFFS = 22, MOTES = 48, STREAMS = 3, STILL = 40, FRAME_MILLIS = 1000 / 24;
/** How big a cell should be, in CSS pixels. */
const CELL = 4;

const channels = color => [color >> 16 & 255, color >> 8 & 255, color & 255];

function mix(a, b, t) {
	const [ar, ag, ab] = channels(a), [br, bg, bb] = channels(b);
	const one = (from, to) => Math.round(from + (to - from) * t);
	return one(ar, br) << 16 | one(ag, bg) << 8 | one(ab, bb);
}

const css = (color, alpha = 255) => `rgba(${channels(color).join()},${alpha / 255})`;

/** A repeatable random number from 0 to 1, the same as in Java. */
function hash(a, b) {
	let h = Math.imul(a, 374761393) + Math.imul(b, 668265263) | 0;
	h = Math.imul(h ^ h >>> 13, 1274126177);
	return ((h ^ h >>> 16) & 0xFFFF) / 65536;
}

/** Smooth repeatable noise from 0 to 1. */
function noise(x, seed) {
	const i = Math.floor(x);
	let t = x - i;
	t = t * t * (3 - 2 * t);
	return hash(i, seed) * (1 - t) + hash(i + 1, seed) * t;
}

const wrap = v => v - Math.floor(v);

export class Scene {
	constructor(canvas) {
		this.canvas = canvas;
		this.moving = false;
		this.started = performance.now();
		this.last = 0;
		new ResizeObserver(() => this.build()).observe(canvas.parentElement);
	}

	/** Colors as numbers, named as in Theme.java. */
	show(theme) {
		this.theme = theme;
		this.build();
	}

	/** Nothing is drawn while nobody can see it move. */
	move(moving) {
		if (this.moving === moving) return;
		this.moving = moving;
		if (moving) requestAnimationFrame(now => this.frame(now));
	}

	frame(now) {
		if (!this.moving) return;
		if (now - this.last >= FRAME_MILLIS) {
			this.last = now;
			this.draw(STILL + (now - this.started) / 1000);
		}
		requestAnimationFrame(next => this.frame(next));
	}

	build() {
		const { clientWidth, clientHeight } = this.canvas.parentElement;
		if (!this.theme || !clientWidth || !clientHeight) return;
		// Whole pixels of the screen for each cell, or some would come out wider than others.
		const cell = Math.max(1, Math.round(CELL * devicePixelRatio)) / devicePixelRatio;
		const width = this.width = Math.ceil(clientWidth / cell), height = this.height = Math.ceil(clientHeight / cell);
		Object.assign(this.canvas, { width, height });
		Object.assign(this.canvas.style, { width: `${width * cell}px`, height: `${height * cell}px` });
		this.peakX = Math.trunc(width * 0.71);
		this.peakY = Math.trunc(height * 0.44);
		this.crater = Math.max(5, Math.trunc(height / 15));
		this.behind = this.layer(g => this.buildSky(g));
		this.front = this.layer(g => {
			this.buildVolcano(g);
			this.hills(g, height * 0.10, 0.05, 71, this.theme.ground);
		});
		this.buildLava();
		this.draw(STILL + (this.moving ? (performance.now() - this.started) / 1000 : 0));
	}

	layer(paint) {
		const canvas = new OffscreenCanvas(this.width, this.height);
		paint(canvas.getContext("2d"));
		return canvas;
	}

	buildSky(g) {
		const { theme, width, height } = this, bands = 18;
		for (let i = 0; i < bands; i++) {
			const t = i / (bands - 1), top = Math.trunc(height * i / bands);
			const color = t < 0.55 ? mix(theme.skyTop, theme.skyMiddle, t / 0.55) : mix(theme.skyMiddle, theme.horizon, (t - 0.55) / 0.45);
			fill(g, 0, top, width, Math.trunc(height * (i + 1) / bands), css(color));
		}
		for (let i = 0; i < Math.trunc(width * height / 260); i++) {
			const x = Math.trunc(hash(i, 1) * width), y = Math.trunc(hash(i, 2) * hash(i, 3) * height * 0.6);
			fill(g, x, y, x + 1, y + 1, css(theme.moon, 40 + Math.trunc(hash(i, 4) * 130)));
		}
		const moon = height * 0.085, moonX = Math.trunc(width * 0.9), moonY = Math.trunc(height * 0.27);
		disc(g, moonX, moonY, moon * 1.5, css(theme.moon, 28));
		disc(g, moonX, moonY, moon, css(theme.moon));
		for (let i = 12; i >= 1; i--) disc(g, this.peakX, this.peakY, height * 0.022 * i, css(theme.lavaCool, 10));
		this.hills(g, height * 0.27, 0.035, 13, mix(theme.ridge, theme.horizon, 0.35));
		this.hills(g, height * 0.20, 0.05, 29, theme.ridge);
	}

	/** Half the width of the volcano at a row: steep at the top and spreading out at the foot. */
	half(row) {
		const t = (row - this.peakY) / (this.height - this.peakY);
		return this.crater + (Math.min(this.width * 0.44, this.height * 0.95) - this.crater) * (0.35 * t + 0.65 * t * t);
	}

	buildVolcano(g) {
		const { theme, height, peakX, peakY, crater } = this;
		for (let y = peakY; y < height; y++) {
			const half = this.half(y);
			const left = Math.trunc(peakX - half - noise(y * 0.3, 5) * 3), right = Math.trunc(peakX + half + noise(y * 0.3, 6) * 3);
			const middle = Math.trunc(peakX + half * 0.12 + (noise(y * 0.22, 7) - 0.5) * half * 0.5);
			fill(g, left, y, middle, y + 1, css(theme.rockShade));
			fill(g, middle, y, right, y + 1, css(theme.rockLit));
			// Loose rock: short streaks of the neighboring shade.
			for (let i = 0; i < 4; i++) {
				if (hash(y, 20 + i) > 0.55) continue;
				const x = left + 2 + Math.trunc(hash(y, 30 + i) * (right - left - 8)), length = 1 + Math.trunc(hash(y, 40 + i) * 5);
				const shaded = x < middle, [own, other] = shaded ? [theme.rockShade, theme.rockLit] : [theme.rockLit, theme.rockShade];
				fill(g, x, y, Math.min(x + length, shaded ? middle : right), y + 1, css(mix(own, other, 0.45)));
			}
			const glow = 1 - (y - peakY) / (height * 0.09);
			if (glow > 0) fill(g, left, y, right, y + 1, css(theme.lavaCool, Math.trunc(glow * 110)));
		}
		fill(g, peakX - crater + 1, peakY, peakX + crater - 1, peakY + 1, css(theme.lavaHot));
		fill(g, peakX - crater + 2, peakY + 1, peakX + crater - 2, peakY + 2, css(theme.lavaCool));
	}

	/** Each piece of lava as x, y, width and how far down its stream it is, from 0 to 1. */
	buildLava() {
		const { height, peakX, peakY } = this, offsets = [-0.55, 0.1, 0.62], lengths = [0.42, 0.8, 0.55];
		this.lava = [];
		for (let s = 0; s < STREAMS; s++) {
			const rows = Math.trunc((height - peakY) * lengths[s]);
			for (let r = 0; r < rows; r++) {
				const y = peakY + 1 + r, t = r / rows;
				const x = Math.trunc(peakX + offsets[s] * this.half(y) * (1 - 0.25 * t) + (noise(r * 0.16, 50 + s) - 0.5) * 7 * Math.min(1, t * 4));
				this.lava.push([x, y, t < 0.25 ? 3 : t < 0.7 ? 2 : 1, t]);
			}
		}
	}

	draw(time) {
		const g = this.canvas.getContext("2d");
		g.drawImage(this.behind, 0, 0);
		this.drawPlume(g, time);
		g.drawImage(this.front, 0, 0);
		for (const [x, y, w, t] of this.lava) {
			const pulse = 0.5 + 0.5 * Math.sin(time * 1.6 - y * 0.22), cool = Math.min(1, Math.max(0, t + 0.45 * pulse - 0.1));
			fill(g, x, y, x + w, y + 1, css(mix(this.theme.lavaHot, this.theme.lavaCool, cool)));
		}
		this.drawMotes(g, time);
	}

	/** Puffs rise from the crater and drift away. All the shaded sides go first, so the cloud reads as one. */
	drawPlume(g, time) {
		const { theme, width, peakX, peakY, crater } = this, cycle = time / 26;
		for (let pass = 0; pass < 2; pass++) {
			for (let i = 0; i < PUFFS; i++) {
				const age = wrap(cycle + i / PUFFS);
				const radius = crater * (0.65 + 2.1 * age) * (0.8 + 0.4 * hash(i, 60)) * Math.min(1, (1 - age) * 7);
				const x = peakX + width * 0.2 * age * age + (hash(i, 61) - 0.5) * crater * (0.8 + 4 * age);
				const y = peakY + crater * 0.5 - Math.pow(age, 0.85) * peakY * 1.15;
				if (pass === 0) disc(g, Math.round(x), Math.round(y), radius, css(theme.dustShade));
				else disc(g, Math.round(x + radius * 0.2), Math.round(y - radius * 0.22), radius * 0.72, css(mix(theme.dustLit, theme.lavaCool, Math.max(0, 1 - age * 5) * 0.75)));
			}
		}
	}

	drawMotes(g, time) {
		for (let i = 0; i < MOTES; i++) {
			const speed = 0.4 + hash(i, 80);
			const x = Math.trunc(wrap(hash(i, 81) + time * 0.006 * speed) * this.width);
			const y = Math.trunc(wrap(hash(i, 82) + time * 0.011 * speed + 0.01 * Math.sin(time * 0.6 + i)) * this.height);
			const glint = 0.5 + 0.5 * Math.sin(time * (0.7 + speed) + i * 2.4);
			fill(g, x, y, x + 1, y + 1, css(i % 6 === 0 ? this.theme.lavaHot : this.theme.moon, 40 + Math.trunc(glint * 120)));
		}
	}

	hills(g, top, detail, seed, color) {
		for (let x = 0; x < this.width; x++) {
			fill(g, x, this.height - Math.trunc(top * (0.6 + 0.55 * noise(x * detail, seed) + 0.18 * noise(x * detail * 5, seed + 1))), x + 1, this.height, css(color));
		}
	}
}

function fill(g, x1, y1, x2, y2, color) {
	if (x2 <= x1 || y2 <= y1) return;
	g.fillStyle = color;
	g.fillRect(x1, y1, x2 - x1, y2 - y1);
}

function disc(g, cx, cy, radius, color) {
	const r = Math.trunc(radius);
	for (let row = -r; row <= r; row++) {
		const half = Math.round(Math.sqrt(radius * radius - row * row));
		fill(g, cx - half, cy + row, cx + half, cy + row + 1, color);
	}
}
