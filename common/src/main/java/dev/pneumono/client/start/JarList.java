package dev.pneumono.client.start;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * What is in which jar, so that nobody has to look for a class in all of them. If two have the same one, the first jar wins, as it does
 * when Java looks for it. Other threads can already read classes while one adds jars.
 */
final class JarList implements Closeable {
	private interface Place {
		byte[] read(String file) throws IOException;
	}

	private final Map<String, Place> places = new ConcurrentHashMap<>(1 << 16);
	private final List<JarFile> jars = new ArrayList<>();

	/** Has to be called in the order of the class path. Returns false if nothing may be added after this. */
	boolean add(URL url) throws IOException {
		if (!url.getProtocol().equals("file")) return false;
		Path path = Path.of(URI.create(url.toString()));
		// There are only folders while the client is being developed.
		if (Files.isDirectory(path)) {
			try (Stream<Path> files = Files.walk(path)) {
				files.filter(file -> file.toString().endsWith(".class")).forEach(file -> places.putIfAbsent(path.relativize(file).toString().replace('\\', '/'), name -> Files.readAllBytes(path.resolve(name))));
			}
			return true;
		}
		// Without "true", which would have Java check the signature of the game's own jar for every class. The game also runs without one.
		JarFile jar = new JarFile(path.toFile(), false, ZipFile.OPEN_READ, JarFile.runtimeVersion());
		jars.add(jar);
		Place place = file -> read(jar, file);
		jar.versionedStream().map(ZipEntry::getName).filter(name -> name.endsWith(".class")).forEach(name -> places.putIfAbsent(name, place));
		return !namesOtherJars(jar);
	}

	/** Java looks at the jars that another one names right after that one, so what comes next is not the next of ours. */
	private static boolean namesOtherJars(JarFile jar) throws IOException {
		ZipEntry manifest = jar.getEntry(JarFile.MANIFEST_NAME);
		if (manifest == null) return false;
		try (BufferedReader lines = new BufferedReader(new InputStreamReader(jar.getInputStream(manifest), StandardCharsets.UTF_8))) {
			// What is about the whole jar ends with an empty line. In the game's own jar, 5 MB of signatures come after it.
			for (String line; (line = lines.readLine()) != null && !line.isEmpty(); ) if (line.regionMatches(true, 0, "Class-Path:", 0, 11)) return true;
		}
		return false;
	}

	/** Null if the class isn't in the list or can't be read, for example because the jar is damaged. */
	byte[] read(String file) {
		Place place = places.get(file);
		if (place == null) return null;
		try {
			return place.read(file);
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private static byte[] read(JarFile jar, String file) throws IOException {
		JarEntry entry = jar.getJarEntry(file);
		byte[] bytes = new byte[Math.toIntExact(entry.getSize())];
		try (InputStream in = jar.getInputStream(entry)) {
			if (in.readNBytes(bytes, 0, bytes.length) != bytes.length || in.read() >= 0) return null;
		}
		CRC32 check = new CRC32();
		check.update(bytes);
		return check.getValue() == entry.getCrc() ? bytes : null;
	}

	Set<String> files() {
		return places.keySet();
	}

	/** Lets go of the jars. Nobody may read any more. */
	@Override
	public void close() throws IOException {
		for (JarFile jar : jars) jar.close();
	}
}
