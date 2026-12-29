package dev.pneumono.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Has Java make its class archive for the next start of the game, see {@link ClassArchive}. Java needs a process for that which
 * does nothing else, for about ten seconds. So this is a small program of its own, which the game starts when it closes.
 */
public final class ArchiveMaker {
	private static final int MAX_MINUTES = 3, TRIES = 10;

	private ArchiveMaker() {}

	/**
	 * Starts this program. It waits until the process that calls this is gone. It runs from a copy, because Windows doesn't replace a
	 * jar that is open, and the player may update the mods in the meantime.
	 */
	public static void start(ClassArchive archive, String reason, int classes, List<String> javaOptions) throws IOException {
		try (ZipOutputStream jar = new ZipOutputStream(Files.newOutputStream(archive.maker))) {
			for (Class<?> part : List.of(ArchiveMaker.class, ClassArchive.class)) {
				String name = part.getName().replace('.', '/') + ".class";
				jar.putNextEntry(new ZipEntry(name));
				try (InputStream in = part.getResourceAsStream("/" + name)) {
					in.transferTo(jar);
				}
			}
		}
		List<String> command = new ArrayList<>(List.of(java(), "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "-Xmx64m", "-cp", archive.maker.toString(), ArchiveMaker.class.getName(),
				Long.toString(ProcessHandle.current().pid()), reason, Integer.toString(classes)));
		command.addAll(javaOptions);
		new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
	}

	public static void main(String[] args) throws IOException, InterruptedException {
		ProcessHandle game = ProcessHandle.of(Long.parseLong(args[0])).orElse(null);
		ClassArchive archive = new ClassArchive(ClassArchive.FOLDER);
		List<String> options = List.of(args).subList(3, args.length);
		try {
			if (game != null) game.onExit().get(MAX_MINUTES, TimeUnit.MINUTES);
			Files.deleteIfExists(archive.log);
			boolean good = java(archive, options, "-Xshare:dump", "-XX:SharedClassListFile=" + archive.newList)
					// Java opens it as it will in the next start, but this ends with an error if it can't.
					&& java(archive, options, "-Xshare:on", "-version");
			if (good) saveNow(archive.newArchive);
			finish(archive, good, args[1], Integer.parseInt(args[2]));
		} catch (ExecutionException | TimeoutException e) {
			// The game hangs. The next one asks again.
		} finally {
			archive.cleanUp();
		}
	}

	private static boolean java(ClassArchive archive, List<String> options, String... more) throws IOException, InterruptedException {
		List<String> command = new ArrayList<>(options);
		command.addFirst(java());
		command.add(ClassArchive.OPTION + archive.newArchive);
		command.addAll(List.of(more));
		ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(archive.log.toFile()));
		builder.environment().remove("CLASSPATH");
		Process java = builder.start();
		if (java.waitFor(MAX_MINUTES, TimeUnit.MINUTES)) return java.exitValue() == 0;
		java.destroyForcibly().waitFor();
		return false;
	}

	/** The Java that runs this, which is the one of the game. Never the javaw.exe of Windows, which shows a message box if it can't start. */
	private static String java() {
		return Path.of(System.getProperty("java.home"), "bin", File.separatorChar == '\\' ? "java.exe" : "java").toString();
	}

	/** So that the computer can't lose power with only a part of the file on its disk. Java makes some of these files read-only. */
	private static void saveNow(Path file) throws IOException {
		if (!file.toFile().setWritable(true)) throw new IOException("Can't write " + file);
		try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
			channel.force(true);
		}
	}

	/** Windows doesn't replace a file while something has it open, such as a virus scanner, or the game if the player started it again already. */
	private static void finish(ClassArchive archive, boolean good, String reason, int classes) throws IOException, InterruptedException {
		for (int i = 1; ; i++) {
			try {
				archive.finish(good, reason, classes);
				return;
			} catch (IOException e) {
				if (i == TRIES) throw e;
				Thread.sleep(1000);
			}
		}
	}
}
