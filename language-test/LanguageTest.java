import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * How much does the programming language matter? Saves the land that our client draws, and draws it again with a small program in Java and with the
 * same program in Rust. Then it measures single jobs of the processor in both languages. See README.md next to this file.
 * java LanguageTest.java --cache <folder with Minecraft from the benchmark> [--scenes 2560x1440:12,854x480:12,854x480:32] [--rounds 2]
 */
public class LanguageTest {
	/** Our client on Vulkan, the way our pack ships it. */
	static final String SETUP = "client-vulkanmod";
	/** Minecraft's land and textures. Only on this computer, and gone when the test is over. */
	static final Path LAND = Bench.HERE.resolve("land"), TOOLS = LAND.resolve("tools"), PROGRAMS = Bench.HERE.resolve("programs");
	static final List<String> LANGUAGES = List.of("Java", "Rust");

	/** A window size and a view distance in chunks. */
	record Scene(String size, int distance) {
		static Scene of(String text) {
			String[] parts = text.split(":");
			return new Scene(parts[0], Integer.parseInt(parts[1]));
		}

		Path land() {
			return LAND.resolve(distance + "-chunks");
		}

		String file() {
			return size + "-" + distance;
		}

		@Override
		public String toString() {
			return size + ", view distance " + distance;
		}
	}

	static List<Scene> scenes = List.of(new Scene("2560x1440", 12), new Scene("854x480", 12), new Scene("854x480", 32));
	static int rounds = 2;
	static double clientSeconds = 3, clientWarmUp = 15, seconds = 2, turn = 8, warmUp = 4;
	static boolean keep, jobs = true;
	static Path out;
	static Client client;
	static final List<String> problems = new ArrayList<>();

	/** Our client with the mod that saves what it draws, in place of the benchmark's own mod. */
	static class Client extends Bench.Game {
		Client() throws Exception {
			super(Bench.VERSIONS.stream().filter(version -> version.id().equals("1.21.11")).findFirst().orElseThrow());
		}

		@Override
		Path benchmarkMod() {
			return Bench.HERE.resolve("mods/language-test-mod-1.0.0.jar");
		}
	}

	public static void main(String[] args) throws Exception {
		for (int i = 0; i < args.length; i++) {
			switch (args[i]) {
				case "--cache" -> Bench.cache = Path.of(args[++i]).toAbsolutePath();
				case "--scenes" -> scenes = Arrays.stream(args[++i].split(",")).map(Scene::of).toList();
				case "--rounds" -> rounds = Integer.parseInt(args[++i]);
				case "--client-seconds" -> clientSeconds = Double.parseDouble(args[++i]);
				case "--client-warm-up" -> clientWarmUp = Double.parseDouble(args[++i]);
				case "--seconds" -> seconds = Double.parseDouble(args[++i]);
				case "--turn" -> turn = Double.parseDouble(args[++i]);
				case "--warm-up" -> warmUp = Double.parseDouble(args[++i]);
				case "--no-jobs" -> jobs = false;
				case "--keep-land" -> keep = true;
				case "--jvm" -> Bench.extraJvm.add(args[++i]);
				default -> throw new IllegalArgumentException(args[i]);
			}
		}
		System.setProperty("java.awt.headless", "true");
		Bench.findClientJars();
		out = Files.createDirectories(Bench.HERE.resolve("results").resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))));
		if (Bench.os().equals("windows")) Bench.FullSpeed.ask(ProcessHandle.current().pid());
		client = new Client();
		try {
			tools();
			run();
		} finally {
			if (!keep) Bench.delete(LAND);
		}
	}

	private static void run() throws Exception {
		StringBuilder text = new StringBuilder("# The same land, drawn by our client, by a small Java program and by the same program in Rust\n\n" + Bench.computer() + "\n");
		List<String> always = List.copyOf(Bench.extraJvm);
		Scene last = null;
		for (Scene scene : scenes) {
			System.out.println("\n" + scene);
			Files.createDirectories(scene.land());
			Bench.size = scene.size.split("x");
			Bench.renderDistance = scene.distance;
			Bench.extraJvm.clear();
			Bench.extraJvm.addAll(always);
			Bench.extraJvm.addAll(List.of("-Dlanguagetest.views=" + scene.land(), "-Dlanguagetest.seconds=" + clientSeconds, "-Dlanguagetest.warmUp=" + clientWarmUp));
			if (!Files.exists(scene.land().resolve("land.bin"))) Bench.extraJvm.add("-Dlanguagetest.land=" + scene.land());
			Map<String, Object> run = client.run(SETUP, Bench.FIRST_SEED, Bench.Press.RIGHT_AWAY, false, out.resolve("client-" + scene.file()));
			if (run.containsKey("error")) {
				problems.add(scene + ": the client said " + run.get("error"));
				continue;
			}
			// The window can come out smaller than it was asked to be.
			String size = (String) run.get("size");
			if (!size.equals(scene.size)) problems.add(scene + ": the window was " + size);
			last = new Scene(size, scene.distance);
			Map<String, List<Map<String, Object>>> small = new LinkedHashMap<>();
			for (int round = 0; round < rounds; round++) {
				// Each goes first as often as the other.
				for (String language : round % 2 == 0 ? LANGUAGES : LANGUAGES.reversed()) {
					Map<String, Object> result = draw(language, last, language.toLowerCase(Locale.ROOT) + "-" + scene.file() + "-" + (round + 1), round == 0);
					if (result != null) small.computeIfAbsent(language, k -> new ArrayList<>()).add(result);
				}
			}
			if (small.size() == LANGUAGES.size()) text.append(scene(scene, last, run, small));
			save(text);
		}
		if (last != null) {
			text.append(control(last));
			save(text);
			if (jobs) text.append(jobs(last));
		}
		save(text);
		System.out.println("\n" + text + problems() + "\nSaved in " + out);
	}

	private static void save(StringBuilder text) throws IOException {
		Files.writeString(out.resolve("language-test.md"), text + problems());
	}

	private static String problems() {
		return "\n## Problems\n\nFull speed from Windows: " + (Bench.FullSpeed.problem == null ? "yes" : Bench.FullSpeed.problem) + "\n"
				+ problems.stream().map(problem -> "- " + problem + "\n").collect(Collectors.joining());
	}

	/** What the small programs need from the game: the library that makes windows, and Java's side of Vulkan, which VulkanMod brings along. */
	private static void tools() throws Exception {
		Files.createDirectories(TOOLS.resolve("natives"));
		Bench.Version version = client.version;
		String vulkan = "META-INF/jars/lwjgl-vulkan-3.3.3.jar", window = switch (Bench.os()) {
			case "windows" -> "windows/x64/org/lwjgl/glfw/glfw.dll";
			default -> "linux/x64/org/lwjgl/glfw/libglfw.so";
		};
		unpack(Bench.download(version.vulkanMod()), vulkan, TOOLS.resolve("lwjgl-vulkan.jar"));
		for (Path library : client.libraries) {
			String name = library.getFileName().toString();
			if (name.equals("lwjgl-glfw-3.3.3-natives-" + Bench.os() + ".jar")) unpack(library, window, windows());
		}
	}

	private static Path windows() {
		return TOOLS.resolve(Bench.os().equals("windows") ? "glfw.dll" : "libglfw.so");
	}

	private static void unpack(Path jar, String name, Path target) throws IOException {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry entry = zip.getEntry(name);
			if (entry == null) throw new IOException(name + " is not in " + jar.getFileName());
			Files.write(target, zip.getInputStream(entry).readAllBytes());
		}
	}

	private static Path rust() {
		return PROGRAMS.resolve(Bench.os().equals("windows") ? "small-rust.exe" : "small-rust");
	}

	/** Draws the land with one of the small programs. Gives back what it measured, or null. */
	private static Map<String, Object> draw(String language, Scene scene, String name, boolean pictures) throws Exception {
		List<String> options = new ArrayList<>(List.of("--land", scene.land().toString(), "--size", scene.size, "--seconds", "" + seconds, "--turn", "" + turn, "--warm-up", "" + warmUp));
		if (pictures) options.addAll(List.of("--pictures", scene.land().toString()));
		return start(language, rust(), name, options);
	}

	/** Runs one of the small programs until it ends by itself. {@code exe} is the Rust program. */
	private static Map<String, Object> start(String language, Path exe, String name, List<String> options) throws Exception {
		System.out.println(LocalTime.now().withNano(0) + "  " + name);
		List<String> command = new ArrayList<>();
		if (language.equals("Java")) {
			// The same Java with the same options and libraries as the client.
			command.add(client.java.toString());
			command.addAll(Bench.PACK_JVM);
			command.add("-Dorg.lwjgl.system.SharedLibraryExtractPath=" + TOOLS.resolve("natives"));
			List<Path> libraries = new ArrayList<>(List.of(PROGRAMS.resolve("small-java.jar"), TOOLS.resolve("lwjgl-vulkan.jar")));
			for (Path library : client.libraries) {
				String file = library.getFileName().toString();
				if (file.startsWith("lwjgl-3.3.3") || file.startsWith("lwjgl-glfw-3.3.3")) libraries.add(library);
			}
			command.addAll(List.of("-cp", libraries.stream().map(Path::toString).collect(Collectors.joining(java.io.File.pathSeparator)), "small.Main"));
		} else {
			command.addAll(List.of(exe.toString(), "--glfw", windows().toString()));
		}
		Path result = out.resolve(name + ".json"), log = out.resolve(name + ".log");
		command.addAll(options);
		command.addAll(List.of("--out", result.toString()));
		ProcessBuilder builder = new ProcessBuilder(command).directory(TOOLS.toFile()).redirectErrorStream(true).redirectOutput(log.toFile());
		builder.environment().remove("JAVA_TOOL_OPTIONS");
		builder.environment().remove("_JAVA_OPTIONS");
		Process process = builder.start();
		Thread stop = new Thread(process::destroyForcibly);
		Runtime.getRuntime().addShutdownHook(stop);
		long end = System.nanoTime() + TimeUnit.MINUTES.toNanos(5);
		boolean ended;
		do {
			if (Bench.os().equals("windows") && process.isAlive()) Bench.FullSpeed.ask(process.pid());
			ended = process.waitFor(2, TimeUnit.SECONDS);
		} while (!ended && System.nanoTime() < end);
		if (!ended) process.destroyForcibly().waitFor();
		Runtime.getRuntime().removeShutdownHook(stop);
		if (ended && process.exitValue() == 0 && Files.exists(result)) return Bench.Json.parse(Files.readString(result));
		problems.add(name + (ended ? " closed early with " + process.exitValue() : " took too long"));
		System.out.println("  FAILED, see " + log);
		return null;
	}

	// The report.

	/** One line of the table: its name, the runs, and what was drawn in them. */
	record Row(String name, List<Map<String, Object>> runs, String picture) {
		/** The middle of all rounds. Standing still is the average of the four directions. */
		double value(boolean turning, String key) {
			return Bench.Report.middle(runs.stream().map(run -> value(run, turning, key)).toList());
		}

		private double value(Map<String, Object> run, boolean turning, String key) {
			return Bench.objects(run, "measured").stream().filter(part -> part.get("picture").equals(picture) && part.get(key) != null
					&& (turning ? part.get("name").equals("turning") : part.get("name").toString().startsWith("yaw "))).mapToDouble(part -> number(part, key)).average().orElse(Double.NaN);
		}

		double fps(boolean turning) {
			return 1e6 / value(turning, "frame");
		}

		/** With the lowest and the highest round. */
		String fpsText(boolean turning) {
			List<Double> all = runs.stream().map(run -> 1e6 / value(run, turning, "frame")).sorted().toList();
			return String.format(Locale.ROOT, runs.size() > 1 ? "%.0f (%.0f to %.0f)" : "%.0f", fps(turning), all.getFirst(), all.getLast());
		}

		String line() {
			return String.format(Locale.ROOT, "| %s | %s | %s | %.0f | %.0f | %.0f | %.0f | %.0f |%n", name, fpsText(true), fpsText(false),
					value(true, "work"), value(true, "mainCpu"), value(true, "card"), value(false, "card"), value(true, "windowActivePercent"));
		}
	}

	static double number(Map<String, Object> map, String key) {
		return map.get(key) instanceof Number number ? number.doubleValue() : Double.NaN;
	}

	private static String scene(Scene scene, Scene real, Map<String, Object> run, Map<String, List<Map<String, Object>>> small) throws IOException {
		Row all = new Row("Our client", List.of(run), "complete"), land = new Row("Our client, only the land", List.of(run), "only land");
		Row java = new Row("Small Java program", small.get("Java"), "land"), rust = new Row("Small Rust program", small.get("Rust"), "land");
		Row javaNothing = new Row("Small Java program, card draws nothing", small.get("Java"), "nothing"), rustNothing = new Row("Small Rust program, card draws nothing", small.get("Rust"), "nothing");
		StringBuilder text = new StringBuilder("\n## " + scene + "\n\n| What runs | FPS looking around | FPS standing still | Main thread works, us per frame | Its processor time, us "
				+ "| Card looking around, us | Card standing still, us | In front, % |\n|---|---|---|---|---|---|---|---|\n");
		for (Row row : List.of(all, land, java, rust, javaNothing, rustNothing)) text.append(row.line());

		text.append("\nWhere the time of a frame goes, looking around, in microseconds:\n\n| | ").append(String.join(" | ", all.name, land.name, java.name, rust.name)).append(" |\n|---|---|---|---|---|\n");
		parts(text, "Finds what is in view", all, land, java, rust, List.of("search"), List.of("search"));
		parts(text, "Lists it and writes the orders for the card", all, land, java, rust, List.of("land"), List.of("list", "record"));
		parts(text, "Hands the orders over", all, land, java, rust, List.of("submit"), List.of("submit"));
		parts(text, "Shows the picture", all, land, java, rust, List.of("present"), List.of("present"));
		text.append("| Everything else |");
		for (Row row : List.of(all, land)) text.append(cell(row.value(true, "work") - sum(row, List.of("search", "land", "submit", "present"))));
		for (Row row : List.of(java, rust)) text.append(cell(row.value(true, "work") - sum(row, List.of("search", "list", "record", "submit", "present"))));
		text.append('\n');
		parts(text, "Waits for the card", all, land, java, rust, List.of("wait", "acquire"), List.of("wait", "acquire"));
		parts(text, "A whole frame", all, land, java, rust, List.of("frame"), List.of("frame"));

		text.append("\nWhat makes the difference, in microseconds per frame:\n\n| | Drawing only the land | No game around it | Rust instead of Java | All |\n|---|---|---|---|---|\n");
		for (String key : List.of("frame", "work")) {
			for (boolean turning : new boolean[] {true, false}) {
				double[] steps = {all.value(turning, key), land.value(turning, key), java.value(turning, key), rust.value(turning, key)};
				text.append("| ").append(key.equals("frame") ? "Whole frame" : "Main thread works").append(turning ? ", looking around |" : ", standing still |");
				for (int i = 0; i < 3; i++) text.append(cell(steps[i] - steps[i + 1]));
				text.append(cell(steps[0] - steps[3])).append('\n');
			}
		}

		double clock = Bench.objects(run, "measured").stream().filter(part -> part.get("name").toString().startsWith("land clock")).mapToDouble(part -> number(part, "cardLand")).average().orElse(Double.NaN);
		text.append(String.format(Locale.ROOT, "%nOn the card, the land alone takes %.0f us in our client standing still, %.0f us in the Java program and %.0f us in the Rust program.%n", clock,
				java.value(false, "card"), rust.value(false, "card")));
		for (Map.Entry<String, List<Map<String, Object>>> entry : small.entrySet()) {
			Map<String, Object> first = entry.getValue().getFirst();
			text.append(String.format(Locale.ROOT, "%s program: ready after %.2f s, %s, %s pictures, %s. What it found in view: %s%n", entry.getKey(), number(first, "readySeconds"), first.get("presentMode"),
					first.get("images"), first.get("graphics"), found(Bench.objects(first, "views"))));
		}
		text.append(pictures(real));
		return text.toString();
	}

	private static void parts(StringBuilder text, String name, Row all, Row land, Row java, Row rust, List<String> client, List<String> small) {
		text.append("| ").append(name).append(" |").append(cell(sum(all, client))).append(cell(sum(land, client))).append(cell(sum(java, small))).append(cell(sum(rust, small))).append('\n');
	}

	private static double sum(Row row, List<String> keys) {
		return keys.stream().mapToDouble(key -> row.value(true, key)).sum();
	}

	private static String cell(double value) {
		return String.format(Locale.ROOT, " %.1f |", value);
	}

	/** Whether the small programs draw the same as the client. */
	private static String found(List<Map<String, Object>> views) {
		boolean same = views.stream().allMatch(view -> Boolean.TRUE.equals(view.get("sameOrder")) && number(view, "draws") == number(view, "clientDraws") && number(view, "indices") == number(view, "clientIndices"));
		return (same ? "exactly the same as our client, " : "NOT the same as our client, ")
				+ views.stream().map(view -> String.format(Locale.ROOT, "%.0f sections with %.0f triangles", number(view, "sections"), number(view, "indices") / 3)).collect(Collectors.joining(", "));
	}

	private static String pictures(Scene scene) throws IOException {
		StringBuilder text = new StringBuilder();
		for (int view = 0; Files.exists(scene.land().resolve("client-" + scene.size + "-view" + view + ".png")); view++) {
			BufferedImage picture = ImageIO.read(scene.land().resolve("client-" + scene.size + "-view" + view + ".png").toFile());
			int[] client = picture.getRGB(0, 0, picture.getWidth(), picture.getHeight(), null, 0, picture.getWidth());
			int[] java = read(scene.land().resolve("java-" + scene.size + "-view" + view + ".ppm")), rust = read(scene.land().resolve("rust-" + scene.size + "-view" + view + ".ppm"));
			text.append("Picture ").append(view + 1).append(": Rust next to Java ").append(difference(java, rust)).append(", next to our client ").append(difference(client, rust)).append(".\n");
		}
		return text.toString();
	}

	private static int[] read(Path file) throws IOException {
		byte[] bytes = Files.readAllBytes(file);
		int from = 0;
		for (int lines = 0; lines < 3; from++) if (bytes[from] == '\n') lines++;
		int[] colors = new int[(bytes.length - from) / 3];
		for (int i = 0; i < colors.length; i++) colors[i] = (bytes[from + i * 3] & 255) << 16 | (bytes[from + i * 3 + 1] & 255) << 8 | bytes[from + i * 3 + 2] & 255;
		return colors;
	}

	private static String difference(int[] a, int[] b) {
		if (a.length != b.length) return "has another size";
		int count = 0, clear = 0, most = 0;
		for (int i = 0; i < a.length; i++) {
			int largest = 0;
			for (int shift = 0; shift < 24; shift += 8) largest = Math.max(largest, Math.abs((a[i] >> shift & 255) - (b[i] >> shift & 255)));
			if (largest > 0) count++;
			if (largest > 2) clear++;
			most = Math.max(most, largest);
		}
		return count == 0 ? "is exactly the same" : String.format(Locale.ROOT, "differs in %.4f%% of all pixels, clearly in %.4f%%, by %d of 255 at most", 100.0 * count / a.length, 100.0 * clear / a.length, most);
	}

	/** Drivers can treat a program by the name of its file, and Minecraft runs as javaw. So this is the Rust program with that name, next to one with its own. */
	private static String control(Scene scene) throws Exception {
		Path named = TOOLS.resolve(Bench.os().equals("windows") ? "javaw.exe" : "java");
		Files.copy(rust(), named, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
		List<String> options = List.of("--land", scene.land().toString(), "--size", scene.size, "--seconds", "1", "--turn", "" + turn, "--warm-up", "" + warmUp);
		Map<String, Object> own = start("Rust", rust(), "control-own-name", options), other = start("Rust", named, "control-javaw", options);
		if (own == null || other == null) return "";
		Row first = new Row("", List.of(own), "land"), second = new Row("", List.of(other), "land");
		return String.format(Locale.ROOT, "%n## Does the name of the file matter?%n%n%s, looking around: the Rust program gets %.0f FPS (%.1f us of work per frame) under its own name and %.0f FPS (%.1f us) as %s.%n", scene,
				first.fps(true), first.value(true, "work"), second.fps(true), second.value(true, "work"), named.getFileName());
	}

	private static final Map<String, String> JOBS = new LinkedHashMap<>();

	static {
		JOBS.put("nothing", "One call from Java to Rust that does nothing");
		JOBS.put("search", "Finds what is in view (12 chunks)");
		JOBS.put("list", "Lists what the card has to draw");
		JOBS.put("mobs", "Moves the arms, legs and heads of 200 mobs");
		JOBS.put("faces", "Turns 16 sections of blocks into faces");
		JOBS.put("noise", "Works out the shape of one new chunk");
		JOBS.put("noiseWide", "The same, four places at once");
	}

	private static String jobs(Scene scene) throws Exception {
		// The same land for every computer, and one that every run has.
		Scene near = scenes.stream().filter(other -> Files.exists(other.land().resolve("land.bin")) && Files.exists(other.land().resolve("views-" + other.size + ".bin"))).findFirst().orElse(scene);
		List<Map<String, Object>> java = new ArrayList<>(), rust = new ArrayList<>();
		for (int round = 0; round < rounds; round++) {
			for (String language : round % 2 == 0 ? LANGUAGES : LANGUAGES.reversed()) {
				List<String> options = new ArrayList<>(List.of("--land", near.land().toString(), "--size", near.size, "--jobs"));
				if (language.equals("Java")) options.add(PROGRAMS.resolve(Bench.os().equals("windows") ? "small.dll" : "libsmall.so").toString());
				Map<String, Object> result = start(language, rust(), "jobs-" + language.toLowerCase(Locale.ROOT) + "-" + (round + 1), options);
				if (result != null) (language.equals("Java") ? java : rust).add(result);
			}
		}
		if (java.isEmpty() || rust.isEmpty()) return "";
		StringBuilder text = new StringBuilder("\n## Single jobs of the processor\n\nIn microseconds. The first time is before Java has turned the code into fast machine code.\n\n"
				+ "| Job | Java | Rust | Rust, called from Java | Rust needs | First time in Java | First time in Rust | Same result |\n|---|---|---|---|---|---|---|---|\n");
		for (Map.Entry<String, String> job : JOBS.entrySet()) {
			String name = job.getKey();
			double inJava = job(java, "jobs", name, "micros"), inRust = job(rust, "jobs", name, "micros"), called = job(java, "rustFromJava", name, "micros");
			Set<Object> results = new HashSet<>();
			for (List<Map<String, Object>> runs : List.of(java, rust)) {
				for (Map<String, Object> run : runs) {
					for (String part : List.of("jobs", "rustFromJava")) if (run.get(part) instanceof Map<?, ?> all && all.get(name) instanceof Map<?, ?> about) results.add(about.get("result"));
				}
			}
			text.append(String.format(Locale.ROOT, "| %s | %s | %s | %s | %s | %s | %s | %s |%n", job.getValue(), micros(inJava), micros(inRust), micros(called),
					Double.isNaN(inJava) || Double.isNaN(inRust) ? "" : String.format(Locale.ROOT, "%.0f%% of Java's time", 100 * inRust / inJava), micros(job(java, "jobs", name, "firstMicros")),
					micros(job(rust, "jobs", name, "firstMicros")), results.size() == 1 ? "yes" : "NO"));
		}
		return text.toString();
	}

	private static double job(List<Map<String, Object>> runs, String part, String name, String key) {
		List<Double> values = runs.stream().filter(run -> run.get(part) instanceof Map<?, ?> all && all.get(name) instanceof Map<?, ?>)
				.map(run -> number(Bench.object(Bench.object(run, part), name), key)).toList();
		return values.isEmpty() ? Double.NaN : Bench.Report.middle(values);
	}

	private static String micros(double value) {
		return Double.isNaN(value) ? "" : String.format(Locale.ROOT, value < 1 ? "%.3f" : "%.1f", value);
	}
}
