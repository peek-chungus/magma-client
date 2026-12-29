package dev.pneumono.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;

/**
 * Java can keep classes ready to use in one big file, a class archive, instead of reading and checking every class again in each
 * start. The Java options name that file, so Java opens it before any of our code runs. If there is none, or if it was made with
 * another Java, other options or other jars, Java does without. And it only takes a class from it that is exactly the same.
 *
 * <p>This knows the files around the archive and when a new one is worth it. {@link ArchiveMaker} makes it after the game.
 *
 * <p>The updater in our packs leaves a mark before a start that can use the archive. A game that ends badly leaves the mark where
 * it is, in case the archive was the reason, and before the next start the updater deletes the archive. If that happens again
 * with the next one, there is no third one until something changes.
 */
public final class ClassArchive {
	/** In the folder that the game runs in. All paths here start from there, as Java's own do. */
	public static final Path FOLDER = Path.of(".pneumono");
	static final String OPTION = "-XX:SharedArchiveFile=";
	private static final int TRIES = 2;
	/** Files of a maker that are older than this are left over from one that was stopped, for example with the computer. */
	private static final long LEFT_OVER_MILLIS = 10 * 60_000;

	/** What Java reads to make an archive: a list of classes, and the ones that don't come with Java. */
	public final Path newList, newClasses;
	final Path archive, newArchive, log, maker;
	private final Path about, inUse, failed;

	public ClassArchive(Path folder) {
		archive = folder.resolve("classes.jsa");
		about = folder.resolve("classes.txt");
		inUse = folder.resolve("classes.in-use");
		failed = folder.resolve("classes.failed");
		newArchive = folder.resolve("new-classes.jsa");
		newList = folder.resolve("new-classes.txt");
		newClasses = folder.resolve("new-classes.jar");
		log = folder.resolve("classes.log");
		maker = folder.resolve("archive-maker.jar");
	}

	/** Whether this Java uses an archive. */
	public static boolean used() {
		return System.getProperty("java.vm.info", "").contains("sharing");
	}

	/** Whether the options that this Java was started with name this archive. */
	public boolean isIn(List<String> javaOptions) {
		return javaOptions.stream().anyMatch(option -> option.startsWith(OPTION) && Path.of(option.substring(OPTION.length())).equals(archive));
	}

	/**
	 * After a game that ended well: whether to make a new archive.
	 *
	 * @param reason  a word that changes when anything changes that the archive depends on
	 * @param used    whether Java used the archive in this game
	 * @param classes how many classes this game loaded
	 */
	public boolean wanted(String reason, boolean used, int classes) throws IOException {
		boolean offered = Files.deleteIfExists(inUse);
		if (Files.exists(newList) && System.currentTimeMillis() - Files.getLastModifiedTime(newList).toMillis() < LEFT_OVER_MILLIS) return false;
		cleanUp();
		if (used) Files.deleteIfExists(failed);
		else if (offered && Files.deleteIfExists(archive)) countFailure();
		String[] last = Files.exists(about) ? Files.readString(about).split(" ") : new String[0];
		if (last.length != 2 || !last[0].equals(reason)) {
			Files.deleteIfExists(failed);
			return true;
		}
		// The first games may not get further than the title screen, and later ones use more classes.
		if (Files.exists(archive)) return used && classes > Integer.parseInt(last[1]) * 1.1;
		return !Files.exists(failed) || Files.size(failed) < TRIES;
	}

	/** Puts the new archive in place, or remembers that it could not be made. */
	void finish(boolean good, String reason, int classes) throws IOException {
		Files.deleteIfExists(about);
		if (good) {
			Files.move(newArchive, archive, StandardCopyOption.REPLACE_EXISTING);
		} else {
			Files.deleteIfExists(archive);
			countFailure();
		}
		Files.writeString(about, reason + " " + classes);
	}

	/**
	 * The game could not ask the maker for one, perhaps because this computer is too slow to do it while the game closes. That
	 * counts like one that failed, or every game would try it again. An older archive stays, because the game still uses it.
	 */
	public void giveUp(String reason, int classes) throws IOException {
		cleanUp();
		countFailure();
		Files.writeString(about, reason + " " + classes);
	}

	/** Deletes what only the maker needs. Java 21 makes its archives read-only, and Windows doesn't delete such files. */
	public void cleanUp() throws IOException {
		newArchive.toFile().setWritable(true);
		for (Path file : List.of(newArchive, newList, newClasses)) Files.deleteIfExists(file);
	}

	/** One byte for each. The updater counts in the same way. */
	private void countFailure() throws IOException {
		Files.write(failed, new byte[1], StandardOpenOption.CREATE, StandardOpenOption.APPEND);
	}
}
