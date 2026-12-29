package dev.pneumono.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * A mod that is loaded only in the starts that ask for it, so it costs nothing in all others. It waits in its own folder
 * instead of "mods". Our install packs start the game with -Dfabric.addMods=@.pneumono/shader-mod.txt, and Fabric Loader
 * then loads every folder named in that file. A missing file means nothing extra is loaded. It is not in "config", because players
 * share that folder with each other, and what a start loads is up to the player of this game alone.
 */
public final class OnDemandMod {
	/** Both are seen from the game folder, which is where launchers start the game. */
	public static final String FOLDER = "shader-mod";
	public static final String LIST = ".pneumono/shader-mod.txt";

	private final Path folder;
	private final Path list;

	public OnDemandMod(Path gameFolder) {
		folder = gameFolder.resolve(FOLDER);
		list = gameFolder.resolve(LIST);
	}

	/** Whether the mod is there and this launcher reads the list. Takes the value of -Dfabric.addMods, or null. */
	public boolean available(String addMods) {
		if (addMods == null || !List.of(addMods.split(File.pathSeparator)).contains("@" + LIST)) return false;
		try (Stream<Path> files = Files.list(folder)) {
			return files.anyMatch(file -> file.toString().endsWith(".jar"));
		} catch (IOException e) {
			return false;
		}
	}

	/** Decides if the next start loads the mod. */
	public void loadNext(boolean load) throws IOException {
		if (load) {
			Files.createDirectories(list.getParent());
			Files.writeString(list, FOLDER);
		} else {
			Files.deleteIfExists(list);
		}
	}
}
