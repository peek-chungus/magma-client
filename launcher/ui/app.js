import { h, picture } from "./dom.js";
import { call, follow } from "./api.js";
import { Scene } from "./scene.js";
import { useTheme } from "./themes.js";
import { note, settle } from "./parts.js";
import { PlayPage } from "./play.js";
import { ModsPage } from "./mods.js";
import { SettingsPage } from "./settings.js";

const scene = new Scene(document.getElementById("scene"));
const bar = document.getElementById("bar"), holder = document.getElementById("page"), drop = document.getElementById("drop");
const pages = { play: new PlayPage(open), mods: new ModsPage(), settings: new SettingsPage(open) };
const NAMES = { play: "Play", mods: "Mods", settings: "Settings" };

let state, current, theme;

function open(name) {
	if (current === name) return;
	current = name;
	document.body.className = name;
	holder.replaceChildren(pages[name].element);
	for (const button of bar.querySelectorAll("nav button")) button.toggleAttribute("aria-current", button.dataset.key === name);
	pages[name].show(state);
	moveScene();
}

/** The scene only moves while somebody can see it, and never for people who asked their computer for less movement. */
function moveScene() {
	scene.move(current === "play" && document.hasFocus() && !document.hidden && !matchMedia("(prefers-reduced-motion: reduce)").matches);
}

for (const [target, event] of [[window, "focus"], [window, "blur"], [document, "visibilitychange"]]) target.addEventListener(event, moveScene);

/* The bar at the top and the edges are the frame that other windows have around them. */

const act = action => call("window", { action });
bar.append(h("nav", { "aria-label": "Pages" }, Object.keys(pages).map(name => h("button", { "data-key": name, onclick: () => open(name) }, NAMES[name]))),
	h("div", { class: "grab" }), h("div", { class: "window" },
		h("button", { title: "Minimize", "aria-label": "Minimize", onclick: () => act("minimize") }, picture("smaller", 11)),
		h("button", { title: "Maximize", "aria-label": "Maximize", onclick: () => act("maximize") }, picture("bigger", 11)),
		h("button", { title: "Close", "aria-label": "Close", class: "close", onclick: () => act("close") }, picture("cross", 11))));
bar.addEventListener("pointerdown", event => {
	if (event.button === 0 && !event.target.closest("button")) act(event.detail === 2 ? "maximize" : "drag");
});
document.body.append(...["n", "e", "s", "w", "ne", "nw", "se", "sw"].map(edge => h("div", { class: `edge ${edge}`, onpointerdown: event => { if (event.button === 0) act(edge); } })));

follow(next => {
	state = next;
	if (theme !== state.settings.theme) scene.show(useTheme(theme = state.settings.theme));
	if (!current) open("play");
	else pages[current].show(state);
	drop.hidden = !state.dragging;
	if (state.trouble) {
		call("trouble_seen");
		settle(state.trouble);
	}
	if (state.added) {
		call("added_seen");
		open("mods");
		pages.mods.added(state.added);
	}
});

// The player may have gone to get Prism, or changed something in a folder, and is back now.
window.addEventListener("focus", () => { if (state) call("look_again"); });
// Without this, dropping a file could open it in place of the launcher.
for (const type of ["dragover", "drop"]) window.addEventListener(type, event => event.preventDefault());
window.addEventListener("contextmenu", event => { if (!event.target.closest("input, .mod")) event.preventDefault(); });
window.addEventListener("unhandledrejection", event => note(event.reason?.message ?? "Something went wrong."));
