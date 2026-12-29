import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * How much does the programming language matter? Saves the land that our client draws, and draws it again with a small program in Java
 * and the same program in Rust.
 * java LanguageTest.java --cache <folder with Minecraft from the benchmark> [--sizes 2560x1440,854x480] [--seconds 3]
 */
public class LanguageTest {
	static final String SETUP = "client-vulkanmod";
	static List<String> sizes = List.of("2560x1440", "854x480");
	static double seconds = 3, warmUp = 15;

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
				case "--sizes" -> sizes = List.of(args[++i].split(","));
				case "--seconds" -> seconds = Double.parseDouble(args[++i]);
				case "--warm-up" -> warmUp = Double.parseDouble(args[++i]);
				case "--jvm" -> Bench.extraJvm.add(args[++i]);
				default -> throw new IllegalArgumentException(args[i]);
			}
		}
		Bench.findClientJars();
		Path out = Files.createDirectories(Bench.HERE.resolve("results").resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))));
		Path land = Files.createDirectories(Bench.HERE.resolve("land"));
		Client client = new Client();
		List<String> always = List.copyOf(Bench.extraJvm);
		for (String size : sizes) {
			Bench.size = size.split("x");
			Bench.extraJvm.clear();
			Bench.extraJvm.addAll(always);
			Bench.extraJvm.addAll(List.of("-Dlanguagetest.views=" + land, "-Dlanguagetest.seconds=" + seconds, "-Dlanguagetest.warmUp=" + warmUp));
			if (size.equals(sizes.getFirst())) Bench.extraJvm.add("-Dlanguagetest.land=" + land);
			Map<String, Object> run = client.run(SETUP, Bench.FIRST_SEED, Bench.Press.RIGHT_AWAY, false, out.resolve("client-" + size));
			System.out.println(Bench.Json.write(run, 0));
		}
	}
}
