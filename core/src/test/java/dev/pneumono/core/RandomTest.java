package dev.pneumono.core;

import dev.pneumono.core.HudPosition.Anchor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Tries many random cases of things that must always hold. The seed is fixed, so a failure happens again. */
class RandomTest {
	private static final int TRIES = 20_000;
	private final Random random = new Random(42);

	private static class Box extends HudModule {
		final Setting.Num size = add(new Setting.Num("size", "Size", 5, 0, 10, 1));
		final Setting.Num smooth = add(new Setting.Num("smooth", "Smooth", 0.15, 0, 1, 0.05));
		final Setting.Choice<Anchor> choice = add(new Setting.Choice<>("choice", "Choice", Anchor.CENTER));

		Box(String id) {
			super(id, "Box " + id, "Shows things", true, Anchor.START, Anchor.END, 4, -4);
		}
	}

	private static List<Box> boxes() {
		return List.of(new Box("fps"), new Box("armor"));
	}

	private void scramble(Box box) {
		box.enabled.set(random.nextBoolean());
		box.background.set(random.nextBoolean());
		box.scale.setFraction(random.nextDouble());
		box.size.setFraction(random.nextDouble());
		box.smooth.setFraction(random.nextDouble());
		box.choice.cycle(random.nextInt(3));
		box.position.moveTo(random.nextInt(2000), random.nextInt(2000), 1000, 600, random.nextInt(300), random.nextInt(300), random.nextInt(8), random.nextInt(8));
	}

	private static String show(List<Box> boxes) {
		StringBuilder out = new StringBuilder();
		for (Box b : boxes) {
			out.append(b.on());
			for (Setting<?> s : b.settings()) out.append(' ').append(s.get());
			out.append(' ').append(b.position.h()).append(b.position.v()).append(b.position.dx()).append(',').append(b.position.dy()).append('\n');
		}
		return out.toString();
	}

	@Test void anySettingsSurviveARestart(@TempDir Path dir) throws Exception {
		Config config = new Config(dir.resolve("c.json"));
		for (int i = 0; i < 500; i++) {
			List<Box> a = boxes(), b = boxes();
			a.forEach(this::scramble);
			config.save(a);
			assertEquals(List.of(), config.load(b));
			assertEquals(show(a), show(b));
		}
	}

	@Test void aDamagedFileNeverStopsTheGame(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("c.json");
		Config config = new Config(file);
		String[] junk = {"null", "[]", "{}", "1e999", "-1", "\"x\"", "NaN", "true", "{", "}", ",", ":", "[", "\"", "\\", "\u0000", "9999999999999999999", "[1,2]", "{\"h\":1}"};
		for (int i = 0; i < 3000; i++) {
			List<Box> a = boxes(), b = boxes();
			a.forEach(this::scramble);
			config.save(a);
			StringBuilder text = new StringBuilder(Files.readString(file));
			for (int n = random.nextInt(4); n >= 0; n--) {
				int from = random.nextInt(text.length()), to = Math.min(text.length(), from + random.nextInt(random.nextBoolean() ? 3 : 40));
				text.replace(from, to, random.nextBoolean() ? junk[random.nextInt(junk.length)] : "");
				if (text.isEmpty()) text.append(' ');
			}
			Files.write(file, text.toString().getBytes(StandardCharsets.UTF_8));
			assertDoesNotThrow(() -> config.load(b), text::toString);
			for (Box box : b) {
				assertTrue(box.size.get() >= 0 && box.size.get() <= 10 && box.scale.get() >= 0.5 && box.scale.get() <= 3, text::toString);
				int x = box.position.x(1000, 100, 100);
				assertTrue(x >= 0 && x <= 900, text::toString);
			}
			assertDoesNotThrow(() -> config.save(b), text::toString);
		}
	}

	@Test void aHudCodeIsRefusedOrComplete() {
		for (int i = 0; i < TRIES; i++) {
			List<Box> a = boxes(), b = boxes();
			a.forEach(this::scramble);
			String code = HudPreset.of(a).code();
			HudPreset.parse(code).apply(b);
			assertEquals(HudPreset.of(a), HudPreset.of(b));
			StringBuilder broken = new StringBuilder(code);
			broken.setCharAt(random.nextInt(code.length()), "0123456789./-SCEabz ".charAt(random.nextInt(20)));
			if (broken.toString().strip().equals(code)) continue;
			assertThrows(IllegalArgumentException.class, () -> HudPreset.parse(broken.toString()), broken::toString);
		}
	}

	@Test void aBoxStaysWhereItIsDropped() {
		for (int i = 0; i < TRIES; i++) {
			int size = 1 + random.nextInt(400), screen = size + 50 + random.nextInt(2000), snap = random.nextInt(8);
			int want = random.nextInt(-500, 2500);
			HudPosition p = new HudPosition(Anchor.START, Anchor.START, 0, 0);
			p.moveTo(want, want, screen, screen, size, size, snap, snap);
			int got = p.x(screen, size, size), possible = Math.clamp(want, 0, Math.max(0, screen - size));
			String what = "screen " + screen + ", box " + size + ", dropped at " + want + ", is at " + got;
			assertTrue(Math.abs(got - possible) <= Math.max(HudPosition.MARGIN, snap), what);
			p.moveTo(got, got, screen, screen, size, size, snap, snap);
			assertEquals(got, p.x(screen, size, size), "moved again without dragging: " + what);
			// With less to show it is somewhere in that space, and one edge or the middle stays.
			int now = random.nextInt(size + 1), at = p.x(screen, now, size);
			assertTrue(at == got || at + now == got + size || Math.abs(at + now / 2.0 - screen / 2.0) <= 0.5, "now " + now + " wide and at " + at + ": " + what);
			assertTrue(p.y(screen, now, size) == got || p.y(screen, now, size) + now == got + size, "now " + now + " high: " + what);
			// Another window size and back.
			int other = p.x(100 + random.nextInt(3000), size, size);
			assertTrue(other >= 0, what);
			assertEquals(got, p.x(screen, size, size), what);
		}
	}

	@Test void theFramePacerNeverWaitsLongerThanAFrame() {
		for (int i = 0; i < 300; i++) {
			FramePacer pacer = new FramePacer();
			long now = 1 + random.nextInt(1_000_000_000);
			int fps = 10 + random.nextInt(250);
			for (int frame = 0; frame < 200; frame++) {
				if (random.nextInt(20) == 0) fps = 5 + random.nextInt(255);
				long start = pacer.begin(now, fps);
				assertTrue(start >= now && start - now <= 1_000_000_000L / fps, start - now + " ns at " + fps + " FPS");
				long asked = pacer.sleepTime(now);
				assertTrue(asked >= 0 && asked <= start - now);
				long slept = asked == 0 ? 0 : asked + random.nextInt(3_000_000);
				if (asked > 0) pacer.slept(asked, slept);
				now = Math.max(now + slept, start);
				pacer.end();
				now += random.nextInt(8) == 0 ? random.nextInt(200_000_000) : random.nextInt(5_000_000);
			}
		}
	}
}
