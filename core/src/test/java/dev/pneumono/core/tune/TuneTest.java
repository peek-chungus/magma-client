package dev.pneumono.core.tune;

import dev.pneumono.core.tune.Hardware.GpuType;
import dev.pneumono.core.tune.TuneHistory.Change;
import dev.pneumono.core.tune.TuneHistory.Layer;
import dev.pneumono.core.tune.Tuner.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TuneTest {
	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			Intel(R) UHD Graphics 620                                        | INTEGRATED | WEAK
			Mesa Intel(R) HD Graphics 520 (SKL GT2)                          | UNKNOWN    | WEAK
			Intel(R) Iris(R) Xe Graphics                                     | INTEGRATED | MODEST
			Intel(R) Arc(TM) 140V GPU (16GB)                                 | INTEGRATED | MODEST
			Intel(R) Arc(TM) Graphics                                        | DISCRETE   | MODEST
			Intel(R) Arc(TM) B580 Graphics                                   | DISCRETE   | GOOD
			Intel(R) Arc(TM) A380 Graphics                                   | DISCRETE   | MODEST
			AMD Radeon(TM) Graphics                                          | INTEGRATED | MODEST
			AMD Radeon(TM) Vega 8 Graphics                                   | INTEGRATED | MODEST
			AMD Radeon(TM) Vega 3 Graphics                                   | INTEGRATED | WEAK
			AMD Radeon(TM) R5 Graphics                                       | INTEGRATED | WEAK
			AMD Radeon 610M                                                  | INTEGRATED | WEAK
			AMD Radeon 780M Graphics                                         | INTEGRATED | MODEST
			AMD Radeon(TM) 8060S Graphics                                    | INTEGRATED | GOOD
			AMD Radeon RX 580 Series                                         | DISCRETE   | GOOD
			AMD Radeon RX 6500 XT                                            | DISCRETE   | GOOD
			AMD Radeon RX 6600 (radeonsi, navi23, LLVM 19.1.7, DRM 3.61)     | UNKNOWN    | FAST
			AMD Radeon RX 9070 XT                                            | DISCRETE   | FAST
			AMD Radeon Pro 5500M OpenGL Engine                               | UNKNOWN    | GOOD
			NVIDIA GeForce GT 710/PCIe/SSE2                                  | UNKNOWN    | WEAK
			NVIDIA GeForce MX350                                             | DISCRETE   | MODEST
			NVIDIA GeForce GTX 960/PCIe/SSE2                                 | UNKNOWN    | MODEST
			NVIDIA GeForce GTX 1060 6GB/PCIe/SSE2                            | UNKNOWN    | GOOD
			NVIDIA GeForce GTX 1650                                          | DISCRETE   | GOOD
			NVIDIA GeForce RTX 3050 Laptop GPU                               | DISCRETE   | GOOD
			NVIDIA GeForce RTX 4070/PCIe/SSE2                                | UNKNOWN    | FAST
			Apple M1                                                         | INTEGRATED | GOOD
			Apple M4 Max                                                     | INTEGRATED | FAST
			llvmpipe (LLVM 20.1.2, 256 bits)                                 | UNKNOWN    | WEAK
			Something New                                                    | INTEGRATED | WEAK
			Something New                                                    | DISCRETE   | MODEST
			Something New                                                    | SOFTWARE   | WEAK
			""")
	void ranksGraphicsCards(String name, GpuType type, GpuPower expected) {
		assertEquals(expected, GpuPower.of(name, type));
	}

	private static Level level(String gpu, int threads, int ram, int game, int pixels) {
		return Tuner.pick(new Hardware(gpu, GpuType.UNKNOWN, "Vulkan", threads, ram, game, pixels)).level();
	}

	@Test void theWeakestPartDecides() {
		int hd = 1920 * 1080;
		String fast = "NVIDIA GeForce RTX 4070";
		assertEquals(Level.VERY_HIGH, level(fast, 16, 32_000, 8_192, hd));
		assertEquals(Level.HIGH, level(fast, 16, 32_000, 2_048, hd));
		assertEquals(Level.MEDIUM, level(fast, 4, 32_000, 8_192, hd));
		assertEquals(Level.LOW, level(fast, 2, 32_000, 8_192, hd));
		assertEquals(Level.LOW, level(fast, 16, 3_900, 2_048, hd));
		assertEquals(Level.LOW, level("Intel(R) UHD Graphics 620", 8, 16_000, 2_048, hd));
		assertEquals(Level.MEDIUM, level("NVIDIA GeForce GTX 1060", 8, 16_000, 2_048, 3840 * 2160));
		assertEquals(Level.VERY_HIGH, level(fast, 0, 0, 0, 0), "unknown numbers must not hold it back");
	}

	@Test void unknownCardGetsAName() {
		assertEquals("Unknown graphics card", new Hardware(null, GpuType.UNKNOWN, "", 0, 0, 0, 0).gpu());
	}

	/** Two settings, with render distance clamped to 16 like the game does when it has little memory. */
	private static class FakeGame implements SettingStore {
		final Map<String, String> values = new HashMap<>(Map.of("render_distance", "12", "clouds", "FANCY"));

		@Override public String get(String id) {
			return values.get(id);
		}

		@Override public boolean accepts(String id, String value) {
			return values.containsKey(id) && (id.equals("clouds") ? value.matches("OFF|FAST|FANCY") : value.matches("\\d+"));
		}

		@Override public void set(String id, String value) {
			values.put(id, id.equals("render_distance") ? Integer.toString(Math.min(16, Integer.parseInt(value))) : value);
		}
	}

	@Test void lowEndModeGoesBackToTheTunedSettings(@TempDir Path dir) {
		FakeGame game = new FakeGame();
		TuneHistory h = new TuneHistory(dir.resolve("t.json"), game);
		h.apply(Layer.AUTO, Map.of("render_distance", "10", "missing_here", "1"));
		h.apply(Layer.LOW_END, Map.of("render_distance", "6", "clouds", "OFF"));
		assertEquals(Map.of("render_distance", new Change("12", "6"), "clouds", new Change("FANCY", "OFF")), h.changes());
		h.undo(Layer.LOW_END);
		assertEquals(Map.of("render_distance", "10", "clouds", "FANCY"), game.values);
		h.undo(Layer.AUTO);
		assertEquals(new FakeGame().values, game.values);
		assertFalse(h.active(Layer.AUTO));
	}

	@Test void neverPicksAnythingHeavier() {
		FakeGame game = new FakeGame();
		assertEquals("6", Tuner.lowEnd(game).get("render_distance"));
		assertEquals("8", Tuner.settings(Level.LOW, game).get("render_distance"));
		assertEquals("FAST", Tuner.settings(Level.LOW, game).get("clouds"));
		assertEquals("12", Tuner.settings(Level.VERY_HIGH, game).get("render_distance"), "a longer render distance costs FPS");
		game.set("render_distance", "4");
		game.set("clouds", "OFF");
		assertEquals("4", Tuner.lowEnd(game).get("render_distance"));
		for (Level level : Level.values()) {
			assertEquals("4", Tuner.settings(level, game).get("render_distance"));
			assertEquals("OFF", Tuner.settings(level, game).get("clouds"));
		}
	}

	@Test void dropsWhatNvidiaAddsToTheName() {
		assertEquals("NVIDIA GeForce RTX 3060", new Hardware("NVIDIA GeForce RTX 3060/PCIe/SSE2", GpuType.UNKNOWN, "OpenGL", 20, 32_000, 4_096, 0).gpu());
	}

	@Test void undoBringsThePresetBackLast(@TempDir Path dir) {
		FakeGame game = new FakeGame() {
			@Override public boolean accepts(String id, String value) {
				return id.equals(SettingStore.PRESET) || super.accepts(id, value);
			}

			@Override public void set(String id, String value) {
				if (id.equals(SettingStore.PRESET)) values.put(id, value);
				else {
					super.set(id, value);
					values.put(SettingStore.PRESET, "CUSTOM");
				}
			}
		};
		game.values.put(SettingStore.PRESET, "FANCY");
		Map<String, String> before = Map.copyOf(game.values);
		TuneHistory h = new TuneHistory(dir.resolve("t.json"), game);
		h.apply(Layer.AUTO, Map.of("render_distance", "10"));
		h.apply(Layer.LOW_END, Map.of("render_distance", "6", "clouds", "OFF"));
		h.undo(Layer.LOW_END);
		assertEquals("CUSTOM", game.get(SettingStore.PRESET));
		h.undo(Layer.AUTO);
		assertEquals(before, game.values);
	}

	@Test void undoingAutoAlsoTurnsLowEndOff(@TempDir Path dir) {
		FakeGame game = new FakeGame();
		TuneHistory h = new TuneHistory(dir.resolve("t.json"), game);
		h.apply(Layer.AUTO, Map.of("render_distance", "10"));
		h.apply(Layer.LOW_END, Map.of("render_distance", "6"));
		h.undo(Layer.AUTO);
		assertEquals(new FakeGame().values, game.values);
		assertFalse(h.active(Layer.LOW_END));
	}

	@Test void tuningTwiceStillRemembersTheOriginal(@TempDir Path dir) {
		FakeGame game = new FakeGame();
		TuneHistory h = new TuneHistory(dir.resolve("t.json"), game);
		h.apply(Layer.AUTO, Map.of("render_distance", "10"));
		h.apply(Layer.AUTO, Map.of("render_distance", "24"));
		assertEquals(Map.of("render_distance", new Change("12", "16")), h.changes());
		h.undo(Layer.AUTO);
		assertEquals("12", game.get("render_distance"));
	}

	@Test void undoKeepsWhatThePlayerChangedSince(@TempDir Path dir) {
		FakeGame game = new FakeGame();
		TuneHistory h = new TuneHistory(dir.resolve("t.json"), game);
		h.apply(Layer.LOW_END, Map.of("render_distance", "6", "clouds", "OFF"));
		game.set("render_distance", "9");
		assertEquals(Map.of("clouds", new Change("FANCY", "OFF")), h.changes(), "the player's own change is not ours");
		h.undo(Layer.LOW_END);
		assertEquals(Map.of("render_distance", "9", "clouds", "FANCY"), game.values);
	}

	/** The screen lists these next to "Undo everything", so each must be what undo really does. */
	@Test void changesListExactlyWhatUndoBringsBack(@TempDir Path dir) {
		FakeGame game = new FakeGame();
		TuneHistory h = new TuneHistory(dir.resolve("t.json"), game);
		h.apply(Layer.AUTO, Map.of("render_distance", "10", "clouds", "FAST"));
		game.set("render_distance", "14");
		assertEquals(Map.of("clouds", new Change("FANCY", "FAST")), h.changes());
		h.apply(Layer.LOW_END, Map.of("render_distance", "6", "clouds", "OFF"));
		assertEquals(Map.of("render_distance", new Change("14", "6"), "clouds", new Change("FANCY", "OFF")), h.changes());
		h.undo(Layer.AUTO);
		assertEquals(Map.of("render_distance", "14", "clouds", "FANCY"), game.values);
	}

	@Test void survivesARestart(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("sub/t.json");
		FakeGame game = new FakeGame();
		TuneHistory h = new TuneHistory(file, game);
		h.load();
		assertFalse(h.asked());
		h.setAsked();
		h.apply(Layer.LOW_END, Map.of("clouds", "OFF"));
		h.save();
		h.save();
		TuneHistory again = new TuneHistory(file, game);
		again.load();
		assertTrue(again.asked());
		assertTrue(again.active(Layer.LOW_END));
		again.undo(Layer.LOW_END);
		assertEquals("FANCY", game.get("clouds"));
	}

	@Test void undoSkipsSavedValuesThatMakeNoSense(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("t.json");
		Files.writeString(file, "{\"asked\":true,\"LOW_END\":{\"clouds\":[\"PUFFY\",\"FANCY\"],\"render_distance\":[\"9\",\"12\"]}}");
		FakeGame game = new FakeGame();
		TuneHistory h = new TuneHistory(file, game);
		h.load();
		assertEquals(Map.of("render_distance", new Change("9", "12")), h.changes());
		h.undo(Layer.LOW_END);
		assertEquals(Map.of("render_distance", "9", "clouds", "FANCY"), game.values);
	}

	@Test void damagedFileIsReported(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("t.json");
		Files.writeString(file, "{\"asked\":true,\"AUTO\":{\"clouds\":[\"FANCY\"]}}");
		TuneHistory h = new TuneHistory(file, new FakeGame());
		assertThrows(IOException.class, h::load);
		assertFalse(h.active(Layer.AUTO));
	}

	@Test void oneDamagedEntryDoesNotLoseTheOtherUndos(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("t.json");
		String damaged = "{\"asked\":\"what\",\"LOW_END\":{\"clouds\":[\"FANCY\"],\"render_distance\":[\"9\",\"12\"]}}";
		Files.writeString(file, damaged);
		FakeGame game = new FakeGame();
		TuneHistory h = new TuneHistory(file, game);
		assertThrows(IOException.class, h::load);
		assertEquals(damaged, Files.readString(dir.resolve("t.json.broken")));
		h.undo(Layer.LOW_END);
		assertEquals("9", game.get("render_distance"));
	}

	@Test void unreadableUndoFileIsBackedUp(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("t.json");
		String cut = "{\"asked\":true,\"AUTO\":{\"clouds\":[\"FANCY\",";
		Files.writeString(file, cut);
		TuneHistory h = new TuneHistory(file, new FakeGame());
		assertThrows(IOException.class, h::load);
		h.save();
		assertEquals(cut, Files.readString(dir.resolve("t.json.broken")));
	}
}
