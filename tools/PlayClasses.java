import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Makes play-ahead.txt, the list of classes that "Fewer freezes" loads while the title screen is up, about 4,000 for each version.
 * An outdated list does no harm, it only helps less. Make it again after an update of Minecraft or of the mods in the packs:
 *
 * <p>1. Start the packaged game with the mods of our pack, "Fewer freezes" off and the Java option -Xlog:class+load:file=title.txt.
 * Quit at the title screen.
 *
 * <p>2. Do the same with file=play.txt, but this time play on a server and in a new world. Whatever you do or see goes on the list:
 * open every menu, chest and F3, hold items, meet and fight mobs, change the weather.
 *
 * <p>3. Run: java tools/PlayClasses.java &lt;names&gt; mc26/src/main/resources/pneumono/play-ahead.txt title.txt play.txt
 * More logs of playing can follow. For 26.4.1, &lt;names&gt; is the game's own jar. 1.21.11 needs mappings.tiny instead, which building
 * the client leaves in ~/.gradle/caches/fabric-loom/1.21.11.
 */
public final class PlayClasses {
	/** Everything in here is loaded, also what did not come up while playing. */
	private static final List<String> ALL_OF = List.of("net.minecraft.client.", "net.minecraft.world.inventory.", "net.minecraft.network.", "net.minecraft.world.item.");
	private static final List<String> BUT_NOT = List.of("net.minecraft.client.data.", "net.minecraft.client.gametest.", "net.minecraft.client.main.", "net.minecraft.client.renderer.debug.", "net.minecraft.client.renderer.gametest.");
	/**
	 * Java's own classes load fast, and the benchmark's are not there for players. The others are the parts of Mixin, which changes
	 * the game's classes while they load. It has to load those itself: if it needs one that another thread is loading, both wait for
	 * each other forever.
	 */
	private static final List<String> SKIP = List.of("java.", "jdk.", "sun.", "com.sun.", "bench.", "org.spongepowered.", "com.llamalad7.");

	public static void main(String[] args) throws IOException {
		if (args.length < 4) {
			System.err.println("java PlayClasses.java <game jar or mappings.tiny> <list to write> <class log up to the title screen> <class log of playing> ...");
			System.exit(1);
		}
		Set<String> before = new HashSet<>(read(Path.of(args[2])));
		Set<String> list = new LinkedHashSet<>();
		for (int i = 3; i < args.length; i++) list.addAll(read(Path.of(args[i])));
		list.removeAll(before);
		int recorded = list.size();
		Path game = Path.of(args[0]);
		// Backwards, so that a nested class comes before the one around it. A mod that adds to the nested one may have to change the
		// one around it too, and Mixin can only do that until it is loaded.
		(game.toString().endsWith(".jar") ? inJar(game) : inMappings(game)).descendingMap().forEach((readable, name) -> {
			if (ALL_OF.stream().anyMatch(readable::startsWith) && BUT_NOT.stream().noneMatch(readable::startsWith) && !readable.endsWith("package-info") && !before.contains(name)) list.add(name);
		});
		Files.write(Path.of(args[1]), list);
		System.out.println(recorded + " classes from playing, " + (list.size() - recorded) + " more by package");
	}

	/** The names in a log that Java made with -Xlog:class+load, in order. Lines look like "[12.3s][info][class,load] some.Name source: ...". */
	private static List<String> read(Path log) throws IOException {
		List<String> names = new ArrayList<>();
		for (String line : Files.readAllLines(log, java.nio.charset.StandardCharsets.ISO_8859_1)) {
			int start = line.indexOf("[class,load] ");
			int end = line.indexOf(" source: ");
			if (start < 0 || end < 0) continue;
			String name = line.substring(start + 13, end).strip();
			String source = line.substring(end + 9);
			boolean madeByJava = name.contains("/") || name.contains("$$") || name.contains("LambdaForm") || source.contains("__JVM_") || source.contains("ClassDefiner") || source.contains("dynamic_proxy");
			if (!madeByJava && !source.startsWith("jrt:") && !source.contains("shared") && SKIP.stream().noneMatch(name::startsWith)) names.add(name);
		}
		return names;
	}

	private static TreeMap<String, String> inJar(Path jar) throws IOException {
		TreeMap<String, String> names = new TreeMap<>();
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			zip.stream().map(ZipEntry::getName).filter(n -> n.endsWith(".class")).map(n -> n.substring(0, n.length() - 6).replace('/', '.')).forEach(n -> names.put(n, n));
		}
		return names;
	}

	/** Readable names to the ones Fabric gives the classes of older versions, such as net.minecraft.class_310. */
	private static TreeMap<String, String> inMappings(Path mappings) throws IOException {
		TreeMap<String, String> names = new TreeMap<>();
		try (var lines = Files.lines(mappings)) {
			List<String> columns = new ArrayList<>();
			lines.forEach(line -> {
				String[] parts = line.split("\t");
				if (columns.isEmpty()) columns.addAll(List.of(parts).subList(2, parts.length));
				else if (parts[0].equals("c")) names.put(parts[columns.indexOf("named")].replace('/', '.'), parts[columns.indexOf("intermediary")].replace('/', '.'));
			});
		}
		return names;
	}
}
