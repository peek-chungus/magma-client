// Small helpers to build pages. Everything that comes from outside goes in as text, never as HTML.

/** h("button", { class: "big", onclick: play }, "Play") */
export function h(tag, props = {}, ...children) {
	const element = document.createElement(tag);
	for (const [key, value] of Object.entries(props ?? {})) {
		if (value === undefined || value === null || value === false) continue;
		if (key.startsWith("on")) element.addEventListener(key.slice(2), value);
		else if (key in element && typeof value !== "string") element[key] = value;
		else element.setAttribute(key, value === true ? "" : value);
	}
	element.append(...children.flat(Infinity).filter(child => child !== undefined && child !== null && child !== false));
	return element;
}

/** Pictures made of pixels, one letter for each. They take the color of the text around them. */
const PICTURES = {
	search: ["..####...", ".#....#..", "#......#.", "#......#.", "#......#.", "#......#.", ".#....##.", "..####.##", ".......##"],
	plus: ["....#....", "....#....", "....#....", "....#....", "#########", "....#....", "....#....", "....#....", "....#...."],
	check: [".........", "........#", ".......##", "......##.", "#....##..", "##..##...", ".####....", "..##.....", "........."],
	cross: ["#.......#", ".#.....#.", "..#...#..", "...#.#...", "....#....", "...#.#...", "..#...#..", ".#.....#.", "#.......#"],
	back: ["....#....", "...#.....", "..#......", ".#.......", "#########", ".#.......", "..#......", "...#.....", "....#...."],
	bin: ["..#####..", "#########", ".........", ".#######.", ".#.#.#.#.", ".#.#.#.#.", ".#.#.#.#.", ".#.#.#.#.", ".#######."],
	down: ["....#....", "....#....", "....#....", "....#....", ".#..#..#.", "..#.#.#..", "...###...", "....#....", "#########"],
	out: ["#####....", "#...#..##", "#.....###", "#....#.##", "#...#...#", "#..#.....", "#......#.", "#......#.", "########."],
	folder: ["####.....", "#...####.", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#########"],
	warning: ["....#....", "...#.#...", "...#.#...", "..#.#.#..", "..#.#.#..", ".#..#..#.", ".#.....#.", "#...#...#", "#########"],
	smaller: [".........", ".........", ".........", ".........", "#########", ".........", ".........", ".........", "........."],
	bigger: ["#########", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#.......#", "#########"],
	more: [".........", ".........", "#.......#", ".#.....#.", "..#...#..", "...#.#...", "....#....", ".........", "........."],
};

export function picture(name, size = 18) {
	const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
	const rows = PICTURES[name];
	for (const [key, value] of Object.entries({ viewBox: `0 0 ${rows[0].length} ${rows.length}`, width: size, height: size, "aria-hidden": "true", "shape-rendering": "crispEdges" })) svg.setAttribute(key, value);
	const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
	path.setAttribute("fill", "currentColor");
	path.setAttribute("d", rows.flatMap((row, y) => [...row.matchAll(/#+/g)].map(run => `M${run.index} ${y}h${run[0].length}v1h-${run[0].length}z`)).join(""));
	svg.append(path);
	return svg;
}

/** 309983559 becomes "310M". */
export function short(number) {
	return new Intl.NumberFormat("en", { notation: "compact", maximumSignificantDigits: 3 }).format(number);
}

export function size(bytes) {
	return bytes < 1e6 ? `${Math.max(1, Math.round(bytes / 1e3))} KB` : bytes < 1e9 ? `${Math.round(bytes / 1e6)} MB` : `${(bytes / 1e9).toFixed(1)} GB`;
}

/** "1 mod", "2 mods" */
export function count(number, word) {
	return `${number} ${word}${number === 1 ? "" : "s"}`;
}
