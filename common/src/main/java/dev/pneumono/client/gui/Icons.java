package dev.pneumono.client.gui;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.core.Module;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The short label and pixel picture each feature has in the menu. A feature without one gets its name and first letter. */
final class Icons {
	/** Pictures are this many cells wide and high. */
	static final int SIZE = 13;

	/** Cells in a row that share a color, so a picture takes few rectangles to draw. */
	private record Run(int x, int y, int length, boolean second) {}

	record Icon(String label, List<Run> runs) {}

	/** '#' is drawn in the main color and '+' in the second one. */
	private static Icon icon(String label, String... rows) {
		List<Run> runs = new ArrayList<>();
		for (int y = 0; y < rows.length; y++) {
			String row = rows[y];
			for (int x = 0; x < row.length(); ) {
				char c = row.charAt(x);
				int end = x;
				while (end < row.length() && row.charAt(end) == c) end++;
				if (c != '.') runs.add(new Run(x, y, end - x, c == '+'));
				x = end;
			}
		}
		return new Icon(label, List.copyOf(runs));
	}

	private static final Map<String, Icon> ALL = Map.ofEntries(
			Map.entry("fast_world_load", icon("Fast loading",
					"....+++++....", "..++##+++++..", ".+++###++##+.", ".++####+###+.", "+++###++####+", "++++#+++###++", "+#+++++++#+++",
					"+###+++++++++", "+####+++##+++", ".####++###++.", ".+##+++##+++.", "..+++++++++..", "....+++++....")),
			Map.entry("quick_start", icon("Quick start",
					".............", "..#......#...", "..##.....##..", "..###....###.", "..####...####", "..#####..####", "..######.####",
					"..#####..####", "..####...####", "..###....###.", "..##.....##..", "..#......#...", ".............")),
			Map.entry("crowds", icon("Servers",
					".............", "...###.......", "..#####.+++..", "..#####+++++.", "..#####+++++.", "...###..+++..", ".............",
					"..#####.++++.", ".#######+++++", ".#######+++++", ".#######+++++", ".#######+++++", ".............")),
			Map.entry("fast_drawing", icon("Fast draw",
					".............", "......#......", "....##.##....", "..##.....##..", ".#.........#.", ".###.....###.", ".#..##.##..+.",
					".#....#....+.", ".#....#....+.", ".#....#....+.", "..##..#..++..", "....###++....", ".............")),
			Map.entry("fast_worlds", icon("Own worlds",
					".............", ".....+++.....", "....+++++....", ".....+++.....", "......#......", "......#......", "......#......",
					"......#......", ".....###.....", "..#########..", "..#########..", "..#########..", ".............")),
			Map.entry("smooth_motion", icon("Smoother",
					".............", ".............", "..###........", ".##.##.....##", "##...##...##.", "......##.##..", ".......###...",
					"..+++........", ".++.++.....++", "++...++...++.", "......++.++..", ".......+++...", ".............")),
			Map.entry("low_latency", icon("Less delay",
					"##...........", "###..........", "####.....+...", "#####.....+..", "######.+...+.", "#######.+..+.", "########.+..+",
					"#####....+..+", "##.##...+..+.", "#...##.....+.", "....##....+..", ".....##......", ".....##......")),
			Map.entry("fewer_freezes", icon("Fewer freezes",
					"......#......", "....#.#.#....", "..#..###..#..", "..##..#..##..", ".####.#.####.", "....##+##....", "#####+++#####",
					"....##+##....", ".####.#.####.", "..##..#..##..", "..#..###..#..", "....#.#.#....", "......#......")),
			Map.entry("background_fps", icon("Idle limit",
					".....####....", "...###.......", "..###...+++++", ".###.......+.", ".###......+..", "###......+...", "###.....+++++",
					"###..........", ".###.........", ".####.....##.", "..##########.", "...########..", ".....####....")),
			Map.entry("particles", icon("Cut particles",
					"..#..........", ".###.....+...", "..#..........", "......#......", ".....###.....", "....#####..+.", ".+...###.....",
					"......#......", "..........#..", "..+......###.", "..........#..", "......+......", ".............")),
			Map.entry("zoom", icon("Zoom",
					"...####......", ".##++++##....", ".#++##++#....", "#+++##+++#...", "#+######+#...", "#+######+#...", "#+++##+++#...",
					".#++##++#....", ".##++++###...", "...####.###..", ".........###.", "..........###", "...........##")),
			Map.entry("fullbright", icon("Fullbright",
					"......#......", ".#....#....#.", "..#.......#..", "....#####....", "...##+++##...", "...#+++++#...", "##.#+++++#.##",
					"...#+++++#...", "...##+++##...", "....#####....", "..#.......#..", ".#....#....#.", "......#......")),
			Map.entry("low_fire", icon("Low fire",
					".............", "......+......", "......#......", ".....##...+..", "..+..###.....", ".....####.#..", "..#.#####.##.",
					".##.##+######", ".#####++####.", "####+++++###.", ".###++++++##.", "..##++++++#..", "....######...")),
			Map.entry("block_outline", icon("Block outline",
					"......#......", "....##.##....", "..##.....##..", "##.........##", "#.##.....##.#", "#...##.##...#", "#.....#.....#",
					"#.....#.....#", "#.....#.....#", "##....#....##", "..##..#..##..", "....#####....", "......#......")),
			Map.entry("shaders", icon("Shaders",
					"......#......", "..#...#...#..", "...#.....#...", ".....###.....", "....#####....", "##.#######.##", "...#######...",
					".............", "+++++++++++++", ".............", "..+++++++++..", ".............", "....+++++....")),
			Map.entry("title_screen", icon("Title screen",
					"....++...+...", ".....++.++...", "......+++....", "......+......", ".....+++.....", "....##+##....", "....##+##....",
					"...###++##...", "..####+###...", "..#########..", ".###########.", "#############", "#############")),
			Map.entry("motion_blur", icon("Motion blur",
					".............", ".......####..", "..++++######.", ".....########", "+++++########", "....#########", ".++++########",
					"+++++########", "....+########", "..++++######.", ".......####..", ".............", ".............")),
			Map.entry("fog", icon("Fog editor",
					".............", "..###...###..", ".#####.#####.", "##...###...##", ".............", "..+++...+++..", ".+++++.+++++.",
					"++...+++...++", ".............", "..###...###..", ".#####.#####.", "##...###...##", ".............")),
			Map.entry("no_fog", icon("No fog",
					"#..........##", "##..####..##.", "..######.##..", ".######.##.#.", ".#####.##.##.", "......##.....", "++++.##.++...",
					"....##.......", "...##.+++++++", "..##.........", ".##.+++......", "##...........", "#...+++++++..")),
			Map.entry("capes", icon("Capes",
					"...##...##...", "...#######...", "..##+++++##..", "..#+++++++#..", "..#+++#+++#..", "..#++###++#..", ".##+#####+##.",
					".#+++###+++#.", ".#+++#+#+++#.", ".#+++++++++#.", "##+++++++++##", "#############", "##.###.###.##")),
			Map.entry("sprint_toggle", icon("Toggle sprint",
					"........##...", "........##...", "....#####....", "+..#..###....", "......####.#.", "++....##.##..", ".....###.....",
					"+....####....", "....##..##...", "####.....#...", "#........##..", ".............", ".............")),
			Map.entry("freelook", icon("Freelook",
					".............", ".............", "...#######...", "..##.....##..", ".##..+++..##.", "##..++#++..##", "#...+###+...#",
					"##..++#++..##", ".##..+++..##.", "..##.....##..", "...#######...", ".............", ".............")),
			Map.entry("freecam", icon("Freecam",
					".............", "..###..###...", ".#+++##+++#..", ".#+++##+++#..", "..###..###...", ".#########..#", ".#########.##",
					".#########+##", ".#########+##", ".#########.##", ".#########..#", ".............", ".............")),
			Map.entry("crosshair", icon("Crosshair",
					"......#......", "......#......", "......#......", "......#......", ".............", "......+......", "####.+++.####",
					"......+......", ".............", "......#......", "......#......", "......#......", "......#......")),
			Map.entry("keep_playing", icon("Keep playing",
					".............", ".............", "...##........", "...####......", "...######....", "...########..", "...######....",
					"...####......", "...##........", ".............", ".............", "########+++++", "########+++++")),
			Map.entry("auto_clicker", icon("Auto clicker",
					"...+.........", "+..+..+......", ".+.+.+.......", "....#........", "++..##....++.", "....###......", "....####.....",
					"....#####....", "....######...", "....#######..", "....####.....", "....#..##....", ".......##....")),
			Map.entry("server_lock", icon("Server lock",
					"....#####....", "...##...##...", "...#.....#...", "...#.....#...", "...#.....#...", ".###########.", ".#+++++++++#.",
					".#+++###+++#.", ".#+++###+++#.", ".#++++#++++#.", ".#++++#++++#.", ".#+++++++++#.", ".###########.")),
			Map.entry("sidebar_and_chat", icon("Sidebar, chat",
					".............", ".###########.", "#############", "##+++++++####", "#############", "##+++++++++##", "#############",
					"##+++++######", "#############", ".###########.", "...###.......", "..###........", "..#..........")),
			Map.entry("items", icon("Item counter",
					"..........###", "..........+##", ".........+.+#", "........+....", ".......+.....", "......+......", ".....+.......",
					"##..+........", ".##+.....#..#", "..##.....#..#", ".#.##.....##.", "#...#....#..#", ".........#..#")),
			Map.entry("food", icon("Saturation",
					".......####..", ".....##++++#.", "....#++++++#.", "...#+++++++#.", "...#+++++++#.", "...#++++++#..", "...#+++++#...",
					"....#+++#....", "...#.###.....", ".###.........", "##.#.........", "####.........", ".##..........")),
			Map.entry("fps", icon("FPS",
					".............", "....#####....", "..##.....##..", ".#....+....#.", ".#......#..#.", "#......##...#", "#+....##...+#",
					"#.....##....#", "#...........#", ".#.........#.", ".#..+++++..#.", ".............", ".............")),
			Map.entry("cps", icon("CPS",
					"...#######...", "..#+++#...#..", "..#+++#...#..", "..#+++#...#..", "..#+++#...#..", "..#########..", "..#.......#..",
					"..#.......#..", "..#.......#..", "..#.......#..", "..#.......#..", "...#.....#...", "....#####....")),
			Map.entry("coordinates", icon("Coords",
					"....#####....", "..#########..", "..###+++###..", ".###+++++###.", ".###+++++###.", ".###+++++###.", "..###+++###..",
					"..#########..", "...#######...", "....#####....", ".....###.....", ".....###.....", "......#......")),
			Map.entry("ping", icon("Ping",
					".............", "..........###", "..........###", "..........###", ".......##.###", ".......##.###", ".......##.###",
					"....##.##.###", "....##.##.###", ".++.##.##.###", ".++.##.##.###", ".++.##.##.###", ".............")),
			Map.entry("clock", icon("Clock",
					"....#####....", "..##.....##..", ".#....+....#.", ".#....+....#.", "#.....+.....#", "#.....+.....#", "#.....++++..#",
					"#...........#", "#...........#", ".#.........#.", ".#.........#.", "..##.....##..", "....#####....")),
			Map.entry("effects", icon("Potion timer",
					"....#####....", ".....#.#.....", ".....#.#.....", ".....#.#.....", "....#...#....", "...#.....#...", "..#.......#..",
					".#+++++++++#.", ".#++#++++++#.", ".#+++++#+++#.", ".#+++++++++#.", "..#+++++++#..", "...#######...")),
			Map.entry("keystrokes", icon("Keystrokes",
					"....#####....", "....#####....", "....#####....", "....#####....", ".............", "++++.####.+++", "++++.####.+++",
					"++++.####.+++", "++++.####.+++", ".............", "..+++++++++..", "..+++++++++..", ".............")),
			Map.entry("armor", icon("Armor",
					".............", ".###.....###.", "#####...#####", "######.######", "#############", "###+#####+###", "##.+#####+.##",
					"...+#####+...", "...+#####+...", "...+#####+...", "...+#####+...", "....#####....", ".............")));

	/** Other words players use for a feature, for the search. */
	private static final Map<String, String> WORDS = Map.ofEntries(
			Map.entry("crowds", "crowd lobby hypixel multiplayer fps lag"),
			Map.entry("motion_blur", "smooth camera shader"),
			Map.entry("fog", "mist haze render distance"),
			Map.entry("no_fog", "mist haze remove clear nether render distance"),
			Map.entry("capes", "cloak cosmetics skin"),
			Map.entry("shaders", "iris beryl pack graphics light sun shadow water"),
			Map.entry("fast_world_load", "world load speed"),
			Map.entry("quick_start", "startup launch boot loading screen"),
			Map.entry("smooth_motion", "smooth stutter lag"),
			Map.entry("low_latency", "low latency input lag response"),
			Map.entry("fewer_freezes", "stutter lag spike hitch smooth"),
			Map.entry("background_fps", "alt tab minimized afk max framerate"),
			Map.entry("particles", "more fps boost lag effects"),
			Map.entry("zoom", "optifine spyglass"),
			Map.entry("fullbright", "night vision brightness gamma dark light"),
			Map.entry("low_fire", "burning flames"),
			Map.entry("block_outline", "overlay highlight selection colour"),
			Map.entry("title_screen", "theme color colour main menu background"),
			Map.entry("sprint_toggle", "auto sprint toggle run running sneak crouch hold"),
			Map.entry("freelook", "free look alt look around perspective 360 camera f5 third person"),
			Map.entry("freecam", "free cam camera fly spectator drone detach"),
			Map.entry("crosshair", "aim cursor reticle dot"),
			Map.entry("sidebar_and_chat", "scoreboard score history messages"),
			Map.entry("keep_playing", "loading screen resource texture pack reload transparent background pause"),
			Map.entry("auto_clicker", "autoclicker click macro afk farm attack use"),
			Map.entry("server_lock", "rules ban allowed hypixel mcc donut donutsmp pika pikanetwork"),
			Map.entry("items", "items totem golden apple pearl arrow count inventory"),
			Map.entry("food", "food hunger eat"),
			Map.entry("fps", "frames performance counter framerate"),
			Map.entry("cps", "clicks per second mouse"),
			Map.entry("coordinates", "coords xyz position direction"),
			Map.entry("ping", "ms delay latency"),
			Map.entry("clock", "real time"),
			Map.entry("effects", "potions potion effects status"),
			Map.entry("keystrokes", "wasd keyboard mouse"),
			Map.entry("armor", "armour durability gear"));

	private Icons() {}

	static String label(Module m) {
		Icon icon = ALL.get(m.id);
		return icon == null ? m.name : icon.label;
	}

	/** The label and everything else the search should find this feature by. */
	static String words(Module m) {
		String words = label(m) + " " + WORDS.getOrDefault(m.id, "");
		return m.category == Module.Category.HUD ? words + " hud size bigger smaller" : words;
	}

	/** Draws the picture with its top left corner at x, y and cells of the given size. */
	static void draw(Draw draw, Module m, int x, int y, int cell, int color, int second) {
		Icon icon = ALL.get(m.id);
		if (icon == null) {
			draw.push(x + SIZE * cell / 2 - 3 * cell / 2, y + 2 * cell, cell);
			draw.plainText(m.name.substring(0, 1), 0, 0, color);
			draw.pop();
			return;
		}
		for (Run run : icon.runs) {
			draw.fill(x + run.x * cell, y + run.y * cell, x + (run.x + run.length) * cell, y + (run.y + 1) * cell, run.second ? second : color);
		}
	}
}
