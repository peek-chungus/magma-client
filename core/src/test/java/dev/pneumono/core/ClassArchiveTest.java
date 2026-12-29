package dev.pneumono.core;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ClassArchiveTest {
	private static final String MODS = "1a2b", OTHER_MODS = "3c4d";

	@TempDir Path game;
	private ClassArchive archive;
	private Path inUse, failed;

	@BeforeEach void make() throws IOException {
		Path folder = Files.createDirectories(game.resolve(ClassArchive.FOLDER));
		archive = new ClassArchive(folder);
		inUse = folder.resolve("classes.in-use");
		failed = folder.resolve("classes.failed");
	}

	/** One start of the game from one of our packs, and after it the maker if it is wanted. Returns whether the game had an archive. */
	private boolean play(String mods, int classes, boolean endsWell, boolean javaLikesIt) throws IOException {
		// This is what the updater does.
		if (Files.exists(archive.archive) && Files.exists(inUse)) {
			Files.delete(archive.archive);
			Files.writeString(failed, Files.exists(failed) ? Files.readString(failed) + "." : ".");
			Files.delete(inUse);
		} else if (Files.exists(archive.archive)) {
			Files.createFile(inUse);
		}
		boolean had = Files.exists(archive.archive);
		if (endsWell && archive.wanted(mods, had && javaLikesIt, classes)) {
			Files.writeString(archive.newArchive, mods);
			archive.finish(true, mods, classes);
		}
		return had;
	}

	@Test void oneIsMadeOnceForTheSameMods() throws IOException {
		assertFalse(play(MODS, 100, true, true));
		for (int i = 0; i < 3; i++) {
			assertTrue(play(MODS, 100, true, true));
			assertFalse(archive.wanted(MODS, true, 100));
		}
		assertTrue(archive.wanted(OTHER_MODS, true, 100));
		assertTrue(play(OTHER_MODS, 100, true, true));
		assertEquals(OTHER_MODS, Files.readString(archive.archive));
	}

	@Test void growsWithTheGame() throws IOException {
		play(MODS, 100, true, true);
		assertFalse(archive.wanted(MODS, true, 109));
		assertTrue(archive.wanted(MODS, true, 120));
	}

	@Test void afterCrashes() throws IOException {
		play(MODS, 100, true, true);
		assertTrue(play(MODS, 100, false, true));
		assertFalse(play(MODS, 100, true, true), "the last game crashed");
		assertTrue(play(MODS, 100, true, true), "that was only once");
		assertTrue(play(MODS, 100, false, true));
		assertFalse(play(MODS, 100, true, true));
		assertTrue(play(MODS, 100, false, true));
		for (int i = 0; i < 3; i++) assertFalse(play(MODS, 100, true, true), "it crashed twice in a row");
		assertFalse(play(OTHER_MODS, 100, true, true));
		assertTrue(play(OTHER_MODS, 100, true, true));
	}

	@Test void ifJavaRefusesIt() throws IOException {
		play(MODS, 100, true, true);
		assertTrue(play(MODS, 100, true, false));
		assertTrue(play(MODS, 100, true, false), "it was made again");
		assertFalse(play(MODS, 100, true, false), "twice is enough");
		assertFalse(Files.exists(archive.archive));
	}

	@Test void onlyOneMakerAtATime() throws IOException {
		Files.writeString(archive.newList, "");
		assertFalse(archive.wanted(MODS, false, 100));
		assertTrue(Files.exists(archive.newList));
		Files.setLastModifiedTime(archive.newList, FileTime.from(Instant.now().minusSeconds(3600)));
		assertTrue(archive.wanted(MODS, false, 100), "that maker was stopped");
		assertFalse(Files.exists(archive.newList));
	}

	/** Java 21 makes its archives read-only, and Windows doesn't delete such files. On other systems this can't fail. */
	@Test void makerStoppedBeforeItWasDone() throws IOException {
		for (Path file : List.of(archive.newArchive, archive.newList, archive.newClasses)) {
			Files.writeString(file, "a part of it");
			Files.setLastModifiedTime(file, FileTime.from(Instant.now().minusSeconds(3600)));
		}
		assertTrue(archive.newArchive.toFile().setReadOnly());
		assertTrue(archive.wanted(MODS, false, 100), "the next game asks for a new one");
		assertFalse(Files.exists(archive.newArchive) || Files.exists(archive.newList) || Files.exists(archive.newClasses));
	}

	@Test void namedInTheJavaOptions() {
		ClassArchive real = new ClassArchive(ClassArchive.FOLDER);
		assertTrue(real.isIn(List.of("-Xmx4g", "-XX:SharedArchiveFile=.pneumono/classes.jsa")));
		assertFalse(real.isIn(List.of("-Xmx4g", "-XX:SharedArchiveFile=other.jsa")));
		assertFalse(real.isIn(List.of()));
	}

	/** Has Java really make one, and then lets a program use it. */
	@Test void realArchive() throws Exception {
		writeSample("java/lang/Object id: 0\n%s id: 1 super: 0 source: %s\n");
		assertEquals("", run(true, "-cp", classPath(ArchiveMaker.class) + File.pathSeparator + classPath(Ask.class), Ask.class.getName()));
		// It deletes this one last.
		for (int i = 0; i < 600 && Files.exists(archive.newClasses); i++) Thread.sleep(100);
		assertEquals(MODS + " 1", Files.readString(archive.archive.resolveSibling("classes.txt")), () -> log());
		assertTrue(Files.exists(archive.archive), () -> log());
		assertFalse(Files.exists(archive.newList) || Files.exists(archive.newClasses) || Files.exists(archive.newArchive));
		String[] load = {"-Xmx100m", "-Xshare:auto", "-Xlog:class+load", ClassArchive.OPTION + ClassArchive.FOLDER.resolve("classes.jsa"), "-cp", classPath(Load.class), Load.class.getName()};
		String output = run(true, load);
		assertTrue(output.lines().anyMatch(line -> line.contains(Sample.class.getName() + " source: shared objects file")), output);
		assertTrue(output.contains("sample 42"), output);
	}

	@Test void unableToMakeOne() throws Exception {
		writeSample("%s id: 1 super: 7 source: %s\n");
		Files.writeString(archive.archive, "an old one");
		run(true, "-cp", classPath(ArchiveMaker.class), ArchiveMaker.class.getName(), "0", MODS, "1");
		assertFalse(Files.exists(archive.archive) || Files.exists(archive.newList) || Files.exists(archive.newClasses) || Files.exists(archive.newArchive));
		assertTrue(archive.wanted(MODS, false, 1), "it could have been bad luck");
		run(true, "-cp", classPath(ArchiveMaker.class), ArchiveMaker.class.getName(), "0", MODS, "1");
		assertFalse(archive.wanted(MODS, false, 1), "it wasn't");
		assertTrue(archive.wanted(OTHER_MODS, false, 1));
	}

	private void writeSample(String list) throws IOException {
		String name = Sample.class.getName().replace('.', '/');
		Files.writeString(archive.newList, list.formatted(name, ClassArchive.FOLDER.resolve("new-classes.jar")));
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(archive.newClasses)); InputStream in = Sample.class.getResourceAsStream("/" + name + ".class")) {
			out.putNextEntry(new ZipEntry(name + ".class"));
			in.transferTo(out);
		}
	}

	private String log() {
		try {
			return Files.readString(archive.log);
		} catch (IOException e) {
			return e.toString();
		}
	}

	/** Runs Java in the game's folder. */
	private String run(boolean good, String... options) throws IOException, InterruptedException {
		List<String> command = new ArrayList<>(List.of(options));
		command.addFirst(Path.of(System.getProperty("java.home"), "bin/java").toString());
		ProcessBuilder builder = new ProcessBuilder(command).directory(game.toFile()).redirectErrorStream(true);
		builder.environment().keySet().removeIf(name -> name.contains("JAVA_"));
		Process process = builder.start();
		String output = new String(process.getInputStream().readAllBytes());
		assertEquals(good, process.waitFor() == 0, output);
		return output;
	}

	private static String classPath(Class<?> type) throws Exception {
		return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
	}

	public static final class Sample {
		public static int answer() {
			return 42;
		}
	}

	/** Like the game, this ends right after it asked for an archive. */
	public static final class Ask {
		public static void main(String[] args) throws IOException {
			ArchiveMaker.start(new ClassArchive(ClassArchive.FOLDER), MODS, 1, List.of("-Xmx100m"));
		}
	}

	/** Like Fabric Loader, this has a class loader of its own that hands the class to Java as bytes. */
	public static final class Load {
		public static void main(String[] args) throws Exception {
			String name = ClassArchiveTest.class.getName() + "$Sample";
			byte[] bytes;
			try (InputStream in = Load.class.getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
				bytes = in.readAllBytes();
			}
			Class<?> sample = new ClassLoader(null) {
				@Override
				protected Class<?> findClass(String wanted) {
					return defineClass(name, bytes, 0, bytes.length);
				}
			}.loadClass(name);
			System.out.println("sample " + sample.getMethod("answer").invoke(null));
		}
	}
}
