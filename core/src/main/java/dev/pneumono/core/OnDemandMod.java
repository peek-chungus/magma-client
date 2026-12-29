package dev.pneumono.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Mods that are loaded only in the starts that ask for them, so they cost nothing in all others. They wait in their own folder
 * instead of "mods". Our install packs start the game with -Dfabric.addMods=@.pneumono/shader-mod.txt, and Fabric Loader
 * then loads every folder named in that file. A missing file means nothing extra is loaded. It is not in "config", because players
 * share that folder with each other, and what a start loads is up to the player of this game alone.
 * <p>
 * A pack can have a second folder, for mods that make room for the others. In the 1.21.11 pack that is VulkanMod, because Iris only
 * runs shader packs next to Sodium, and only one of the two can draw the game. Then the file always names one of the folders.
 */
public final class OnDemandMod {
	/** All three are seen from the game folder, which is where launchers start the game. Updater.java and build_pack.py have the same names. */
	public static final String FOLDER = "shader-mod";
	public static final String OTHERWISE = "no-shader-mod";
	public static final String LIST = ".pneumono/shader-mod.txt";

	private final Path folder;
	private final Path otherwise;
	private final Path list;

	public OnDemandMod(Path gameFolder) {
		folder = gameFolder.resolve(FOLDER);
		otherwise = gameFolder.resolve(OTHERWISE);
		list = gameFolder.resolve(LIST);
	}

	/** Whether the mods are there and this launcher reads the list. Takes the value of -Dfabric.addMods, or null. */
	public boolean available(String addMods) {
		return addMods != null && List.of(addMods.split(File.pathSeparator)).contains("@" + LIST) && !jars().isEmpty();
	}

	/** The mods that a start loads if it was asked to. */
	public List<Path> jars() {
		return jars(folder);
	}

	/** The mods that all other starts load instead. */
	public List<Path> jarsOtherwise() {
		return jars(otherwise);
	}

	private static List<Path> jars(Path folder) {
		try (Stream<Path> files = Files.list(folder)) {
			return files.filter(file -> file.toString().endsWith(".jar")).sorted().toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	/** Decides which mods the next start loads. */
	public void loadNext(boolean load) throws IOException {
		if (!load && jarsOtherwise().isEmpty()) {
			Files.deleteIfExists(list);
			return;
		}
		String wanted = load ? FOLDER : OTHERWISE;
		// Nearly every start asks for what is there already.
		if (!Files.exists(list) || !Files.readString(list).equals(wanted)) WholeFile.save(list, wanted);
	}
}
