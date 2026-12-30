package dev.pneumono.client.gui;

import dev.pneumono.client.Modules;
import dev.pneumono.core.Module;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/** Tiles of one tab of the menu that belong together, with a title above them. */
record TileGroup(String title, List<Module> modules) {
	/** What nobody else needs. Whoever does not fight other players never has to open this tab. */
	static final List<TileGroup> PVP = List.of(
			of("Clicks and keys", "cps", "keystrokes"));
	static final List<TileGroup> HUD = groups(List.of(Module.Category.HUD),
			of("Info", "fps", "ping", "coordinates", "clock"),
			of("Your player", "armor", "effects", "food", "items"));
	static final List<TileGroup> GAME = groups(List.of(Module.Category.VISUAL, Module.Category.GAMEPLAY),
			of("See better", "fullbright", "no_fog", "zoom", "crosshair"),
			of("Playing", "sprint_toggle", "sidebar_and_chat", "keep_playing", "auto_clicker", "freelook", "freecam", "server_lock"),
			of("Looks", "low_fire", "block_outline", "shaders", "motion_blur", "fog", "capes", "title_screen"));
	static final List<TileGroup> SPEED = groups(List.of(Module.Category.PERFORMANCE),
			of("More FPS", "fast_drawing", "crowds", "particles", "background_fps"),
			of("Smoother", "smooth_motion", "low_latency", "fewer_freezes"),
			of("Worlds and loading", "fast_world_load", "fast_worlds", "quick_start"));

	private static TileGroup of(String title, String... ids) {
		return new TileGroup(title, Arrays.stream(ids).flatMap(id -> Modules.TILES.stream().filter(m -> m.id.equals(id))).toList());
	}

	/** Every tile of these categories that is not on the PvP tab. One that nobody put into a group goes into the last one, so that no feature gets lost. */
	private static List<TileGroup> groups(List<Module.Category> categories, TileGroup... groups) {
		List<Module> rest = new ArrayList<>(Modules.TILES.stream().filter(m -> categories.contains(m.category)).toList());
		for (TileGroup group : PVP) rest.removeAll(group.modules);
		for (TileGroup group : groups) rest.removeAll(group.modules);
		if (!rest.isEmpty()) {
			TileGroup last = groups[groups.length - 1];
			groups[groups.length - 1] = new TileGroup(last.title, Stream.concat(last.modules.stream(), rest.stream()).toList());
		}
		return List.of(groups);
	}
}
