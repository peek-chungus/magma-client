package dev.pneumono.client.gui;

import dev.pneumono.client.Modules;
import dev.pneumono.core.Module;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Which tiles each tab of the menu has, and in which order. */
final class TileOrder {
	/** What nobody else needs. Whoever does not fight other players never has to open this tab. */
	static final List<Module> PVP = modules("cps", "keystrokes", "anti_drop");
	static final List<Module> HUD = tab(List.of(Module.Category.HUD), "fps", "ping", "coordinates", "clock", "armor", "effects", "saturation", "items");
	static final List<Module> GAME = tab(List.of(Module.Category.VISUAL, Module.Category.GAMEPLAY), "fullbright", "no_fog", "zoom", "crosshair",
			"sprint_toggle", "sidebar_and_chat", "keep_playing", "auto_clicker", "freelook", "freecam",
			"low_fire", "block_outline", "shaders", "motion_blur", "fog", "capes", "title_screen");
	static final List<Module> SPEED = tab(List.of(Module.Category.PERFORMANCE), "fast_drawing", "crowds", "particles", "background_fps",
			"smooth_motion", "low_latency", "fewer_freezes", "fast_world_load", "fast_worlds", "quick_start");

	private TileOrder() {}

	private static List<Module> modules(String... ids) {
		return Arrays.stream(ids).flatMap(id -> Modules.TILES.stream().filter(m -> m.id.equals(id))).toList();
	}

	/** Every tile of these categories that is not on the PvP tab. One that is not named comes last, so that no feature gets lost. */
	private static List<Module> tab(List<Module.Category> categories, String... ids) {
		List<Module> tiles = new ArrayList<>(modules(ids));
		for (Module m : Modules.TILES) if (categories.contains(m.category) && !tiles.contains(m) && !PVP.contains(m)) tiles.add(m);
		return List.copyOf(tiles);
	}
}
