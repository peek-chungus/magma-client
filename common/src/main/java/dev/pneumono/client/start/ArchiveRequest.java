package dev.pneumono.client.start;

import dev.pneumono.core.ArchiveMaker;
import dev.pneumono.core.ClassArchive;
import dev.pneumono.core.Fingerprint;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.ClassReader;

import javax.management.JMException;
import javax.management.ObjectName;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * When the game closes, this writes down for {@link ArchiveMaker} which classes the game used, in the way in which the next
 * start will define them: with the changes that {@link KeptClasses} has. Nothing happens unless the Java options name an archive.
 */
final class ArchiveRequest {
	/** Java refuses an archive that was made without the same ones of these. */
	private static final Pattern NEEDED = Pattern.compile("--.*|-XX:[+-](Use|Unlock|ZGen|Compact|Bytecode|EnableJVMCI).*|-XX:ObjectAlignmentInBytes=.*|-Xmx.*|-Xverify.*");
	/** Making an archive, Java takes half a minute to read through 4 MB of signatures, which is what the game's own jar has. */
	private static final int MAX_SIGNATURES = 500_000;
	/** An archive has up to 200 MB, and the old one is still there while a new one is made. With less space than this there is none. */
	private static final long MIN_SPACE = 1L << 30;

	private final KeptClasses kept;
	private final long deadline;
	private final List<ZipFile> classPath = new ArrayList<>();
	/** The number of each class in the list. Negative for one that can't be in the archive. */
	private final Map<String, Integer> numbers = new HashMap<>();
	private final StringBuilder list = new StringBuilder();
	private ZipOutputStream jar;

	private ArchiveRequest(KeptClasses kept, long deadline) {
		this.kept = kept;
		this.deadline = deadline;
	}

	/** The game ended well, and its window is gone. */
	static void send(KeptClasses kept, int classes, long deadline) throws IOException, JMException {
		List<String> options = ManagementFactory.getRuntimeMXBean().getInputArguments();
		ClassArchive archive = new ClassArchive(ClassArchive.FOLDER);
		if (!archive.isIn(options) || !Files.isSameFile(FabricLoader.getInstance().getGameDir(), Path.of(""))) return;
		new ArchiveRequest(kept, deadline).send(archive, options, classes);
	}

	private void send(ClassArchive archive, List<String> options, int classes) throws IOException, JMException {
		List<String> needed = new ArrayList<>(options.stream().filter(NEEDED.asMatchPredicate()).toList());
		String path = classPath();
		if (!path.isEmpty()) needed.addAll(List.of("-cp", path));
		Fingerprint reason = new Fingerprint().add(kept.fingerprint);
		needed.forEach(reason::add);
		String text = Long.toHexString(reason.value());
		if (!archive.wanted(text, ClassArchive.used(), classes) || Files.getFileStore(ClassArchive.FOLDER).getUsableSpace() < MIN_SPACE) return;
		try {
			write(archive);
			ArchiveMaker.start(archive, text, classes, needed);
		} catch (IOException | JMException | RuntimeException e) {
			archive.giveUp(text, classes);
			throw e;
		}
	}

	/** The start of the game's class path. Java wants the same jars there as when the archive was made, and allows more after them. */
	private String classPath() throws IOException {
		List<String> paths = new ArrayList<>();
		for (String path : System.getProperty("java.class.path").split(File.pathSeparator)) {
			if (!Files.isRegularFile(Path.of(path))) break;
			ZipFile file = new ZipFile(path);
			ZipEntry manifest = file.getEntry("META-INF/MANIFEST.MF");
			if (manifest != null && manifest.getSize() > MAX_SIGNATURES) break;
			classPath.add(file);
			paths.add(path);
		}
		return String.join(File.pathSeparator, paths);
	}

	private void write(ClassArchive archive) throws IOException, JMException {
		Map<String, List<String>> loaded = loaded();
		for (String loader : List.of("<bootstrap>", "platform", "app")) {
			for (String name : loaded.getOrDefault(loader, List.of())) {
				if (numbers.containsKey(name) || loader.equals("app") && classPath.stream().noneMatch(jar -> jar.getEntry(name + ".class") != null)) continue;
				line(name, "");
			}
		}
		try (ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(archive.newClasses), 1 << 20))) {
			jar = out;
			out.setMethod(ZipOutputStream.STORED);
			for (String name : loaded.getOrDefault("knot", List.of())) add(name, archive);
			for (String name : kept.madeUp()) add(name.replace('.', '/'), archive);
		}
		Files.writeString(archive.newList, list);
	}

	private int line(String name, String rest) {
		int number = numbers.size();
		numbers.put(name, number);
		list.append(name).append(" id: ").append(number).append(rest).append('\n');
		return number;
	}

	/** Java wants to know the parents of each class, and they have to come first. */
	private int add(String name, ClassArchive archive) throws IOException {
		Integer known = numbers.get(name);
		if (known != null) return known;
		if (System.nanoTime() > deadline) throw new IOException("No time left");
		byte[] bytes = kept.nextTime(name.replace('/', '.'));
		if (bytes == null) return leaveOut(name);
		ClassReader reader = new ClassReader(bytes);
		int parent = add(reader.getSuperName(), archive);
		StringBuilder rest = new StringBuilder(" super: ").append(parent);
		String[] interfaces = reader.getInterfaces();
		for (int i = 0; i < interfaces.length; i++) {
			int number = add(interfaces[i], archive);
			rest.append(i == 0 ? " interfaces: " : " ").append(number);
			parent = Math.min(parent, number);
		}
		if (parent < 0) return leaveOut(name);
		ZipEntry entry = new ZipEntry(name + ".class");
		entry.setSize(bytes.length);
		CRC32 check = new CRC32();
		check.update(bytes);
		entry.setCrc(check.getValue());
		jar.putNextEntry(entry);
		jar.write(bytes);
		return line(name, rest.append(" source: ").append(archive.newClasses).toString());
	}

	private int leaveOut(String name) {
		numbers.put(name, -1);
		return -1;
	}

	/** The classes in memory, by the name of the loader they came from. Java only has them as a text, a tree of loaders. */
	private static Map<String, List<String>> loaded() throws JMException {
		String tree = (String) ManagementFactory.getPlatformMBeanServer().invoke(new ObjectName("com.sun.management:type=DiagnosticCommand"), "vmClassloaders",
				new Object[] {new String[] {"show-classes=true"}}, new String[] {String[].class.getName()});
		Map<String, List<String>> loaded = new HashMap<>();
		List<String> names = new ArrayList<>();
		for (String line : (Iterable<String>) tree.lines()::iterator) {
			int loader = line.indexOf("+-- ");
			if (loader >= 0) {
				names = loaded.computeIfAbsent(line.substring(loader + 4).split("[\"@,]+")[line.charAt(loader + 4) == '"' ? 1 : 0].strip(), name -> new ArrayList<>());
				continue;
			}
			String name = line.substring(line.lastIndexOf(' ') + 1);
			// Leaves out arrays, classes without a name of their own, which have a slash in it, and "(119 classes)".
			if (!name.isEmpty() && "[|".indexOf(name.charAt(0)) < 0 && name.indexOf('/') < 0 && !name.endsWith(")") && !name.contains("$Proxy")) names.add(name.replace('.', '/'));
		}
		return loaded;
	}
}
