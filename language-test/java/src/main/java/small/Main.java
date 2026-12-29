package small;

import dev.pneumono.core.KeptView;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Draws the saved land from the same places as the client did and writes down how long that takes. No game, no mobs, no sky, no menus.
 * The Rust program next to this one has the same parts with the same names, so that the only difference is the language.
 * java small.Main --land folder --size 854x480 --out file [--pictures folder] [--seconds 3] [--turn 10] [--warm-up 5] [--check]
 * With --jobs file, it measures single jobs of the processor instead, without a window. The file is the Rust library.
 */
public final class Main {
	/** How long nothing gets measured after the view changed, in seconds, and how fast it turns, in degrees per second. */
	private static final double SETTLE = 0.5, TURN = 36;

	private static Path folder, out = Path.of("small-java.json"), pictures, jobs;
	private static String size = "854x480";
	private static double seconds = 3, turn = 10, warmUp = 5;
	private static boolean check;

	private final Window window;
	private final Card card;
	private final Files.Land land;
	private final Files.Views views;
	private final Search search;
	private final KeptView kept = new KeptView();
	private final Draws.Batches[] batches;
	private final Meter meter = new Meter();
	private long last = System.nanoTime();
	private int frame;

	private Main() throws IOException {
		land = new Files.Land(folder);
		views = Files.Views.read(folder, size);
		Files.Textures textures = Files.Textures.read(folder);
		window = new Window("Small Java program", views.width(), views.height());
		card = new Card(window, land, textures, folder, views.width(), views.height(), check);
		card.clear = views.views()[0].clear();
		search = new Search(land);
		batches = new Draws.Batches[land.layers.length];
		for (int i = 0; i < batches.length; i++) batches[i] = new Draws.Batches();
	}

	public static void main(String[] args) throws IOException {
		for (int i = 0; i < args.length; i++) {
			switch (args[i]) {
				case "--check" -> check = true;
				case "--jobs" -> jobs = Path.of(args[++i]);
				case "--land" -> folder = Path.of(args[++i]);
				case "--size" -> size = args[++i];
				case "--out" -> out = Path.of(args[++i]);
				case "--pictures" -> pictures = Path.of(args[++i]);
				case "--seconds" -> seconds = Double.parseDouble(args[++i]);
				case "--turn" -> turn = Double.parseDouble(args[++i]);
				case "--warm-up" -> warmUp = Double.parseDouble(args[++i]);
				default -> throw new IllegalArgumentException("unknown option " + args[i]);
			}
		}
		if (jobs != null) {
			java.nio.file.Files.writeString(out, Jobs.run(folder, size, jobs));
			return;
		}
		long began = System.nanoTime();
		Main program = new Main();
		double ready = (System.nanoTime() - began) / 1e9;
		try (Window window = program.window) {
			program.run(ready);
			program.card.finish();
		}
	}

	private void run(double ready) throws IOException {
		List<String> measured = new ArrayList<>(), found = new ArrayList<>();
		turn(warmUp, 1, "");
		for (int times = 1; times >= 0; times--) {
			String picture = times == 1 ? "land" : "nothing";
			for (int view = 0; view < views.views().length; view++) {
				measured.add(stand(view, seconds, times, picture));
				if (times == 1) found.add(compare(view));
			}
			measured.add(turn(turn, times, picture));
		}
		if (pictures != null) pictures();
		java.nio.file.Files.writeString(out, String.format(Locale.ROOT, """
				{
					"program": "Java",
					"graphics": "%s",
					"size": "%s",
					"presentMode": "%s",
					"images": %d,
					"readySeconds": %.3f,
					"searches": %s,
					"views": [
						%s
					],
					"measured": [
						%s
					]
				}
				""", card.name, size, card.presentMode, card.images(), ready, Arrays.toString(kept.steps), String.join(",\n\t\t", found), String.join(",\n\t\t", measured)));
	}

	/** One frame, start to end. {@code times} is how often everything is drawn: 1, or 0 to see how fast it would go with an endlessly fast card. */
	private void frame(int view, float[] camera, int times) {
		long time = System.nanoTime();
		window.pollEvents();
		if (window.shouldClose()) throw new IllegalStateException("somebody closed the window");
		time = meter.add(Meter.EVENTS, time);

		int frame = this.frame;
		this.frame = (frame + 1) % land.frames;
		card.await(frame);
		card.times(frame, meter);
		time = meter.add(Meter.WAIT, time);
		int picture = card.acquire(frame);
		time = meter.add(Meter.ACQUIRE, time);

		Files.View about = views.views()[view];
		double[] eyes = about.eyes();
		switch (kept.step(camera, eyes[0], eyes[1], eyes[2], search.section(eyes), 0, false, time)) {
			case KEEP -> {}
			case WIDE -> search.run(kept.wide, eyes);
			case EXACT -> search.run(camera, eyes);
		}
		time = meter.add(Meter.SEARCH, time);

		long list = card.list(frame);
		int count = 0;
		for (int layer = 0; layer < batches.length; layer++) count = Draws.write(land, layer, search, eyes, times, list, count, batches[layer]);
		card.values(frame, about, camera);
		time = meter.add(Meter.LIST, time);

		card.record(frame, picture, eyes, batches);
		time = meter.add(Meter.RECORD, time);
		card.submit(frame, picture);
		time = meter.add(Meter.SUBMIT, time);
		card.present(picture);
		time = meter.add(Meter.PRESENT, time);
		meter.frame(time - last, window.active());
		last = time;
	}

	/** Looks from one of the four saved places, until the list of what is in view is for exactly this view. */
	private float[] settle(int view, int times) {
		float[] camera = views.views()[view].camera();
		long began = System.nanoTime();
		while ((System.nanoTime() - began) / 1e9 < SETTLE) frame(view, camera, times);
		return camera;
	}

	private String stand(int view, double seconds, int times, String picture) {
		float[] camera = settle(view, times);
		meter.start();
		while (meter.seconds() < seconds) frame(view, camera, times);
		return String.format(Locale.ROOT, "{%s\"name\": \"yaw %.0f\", \"picture\": \"%s\"}", meter.stop(), views.views()[view].yaw(), picture);
	}

	/** Looks around. */
	private String turn(double seconds, int times, String picture) {
		settle(0, times);
		Files.View about = views.views()[0];
		meter.start();
		while (meter.seconds() < seconds) {
			double yaw = meter.seconds() * TURN % 360;
			frame(0, Camera.times(about.projection(), Camera.rotation((float) yaw, about.pitch())), times);
		}
		return String.format(Locale.ROOT, "{%s\"name\": \"turning\", \"picture\": \"%s\"}", meter.stop(), picture);
	}

	/** Whether the list of what is in view is the same as the client's. */
	private String compare(int view) {
		Files.View about = views.views()[view];
		List<Integer> mine = new ArrayList<>(), theirs = new ArrayList<>();
		for (int i = 0; i < search.areaCount; i++) {
			int area = search.areas[i];
			for (int j = 0; j < search.counts[area]; j++) mine.add(area * Files.SECTIONS + search.places[area * Files.SECTIONS + j]);
		}
		for (int[] section : about.sections()) theirs.add(section[0] * Files.SECTIONS + section[1]);
		Set<Integer> missing = new HashSet<>(theirs), extra = new HashSet<>(mine);
		missing.removeAll(new HashSet<>(mine));
		extra.removeAll(new HashSet<>(theirs));
		int commands = 0, calls = 0;
		for (Draws.Batches layer : batches) {
			calls += layer.size;
			for (int i = 0; i < layer.size; i++) commands += layer.count(i);
		}
		long list = card.list((frame + land.frames - 1) % land.frames), indices = 0;
		for (int i = 0; i < commands; i++) indices += MemoryUtil.memGetInt(list + (long) i * Draws.COMMAND);
		return String.format(Locale.ROOT, "{\"yaw\": %.0f, \"sections\": %d, \"missing\": %d, \"extra\": %d, \"sameOrder\": %s, \"areas\": %d, \"draws\": %d, \"clientDraws\": %d, "
				+ "\"indices\": %d, \"clientIndices\": %d}", about.yaw(), mine.size(), missing.size(), extra.size(), mine.equals(theirs), calls, commands,
				Arrays.stream(about.layers()).mapToInt(Files.Layer::draws).sum(), indices, Arrays.stream(about.layers()).mapToLong(Files.Layer::indices).sum());
	}

	private void pictures() throws IOException {
		for (int view = 0; view < views.views().length; view++) {
			settle(view, 1);
			byte[] colors = card.picture((frame + land.frames - 1) % land.frames, views.views()[view].eyes(), batches);
			try (OutputStream file = java.nio.file.Files.newOutputStream(pictures.resolve("java-" + size + "-view" + view + ".ppm"))) {
				file.write(("P6\n" + card.width + " " + card.height + "\n255\n").getBytes(StandardCharsets.US_ASCII));
				file.write(colors);
			}
		}
	}
}
