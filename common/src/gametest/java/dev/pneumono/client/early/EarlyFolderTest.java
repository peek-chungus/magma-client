package dev.pneumono.client.early;

import dev.pneumono.test.WorldLoadTest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** What the start of the game does with the folders of early worlds that a crash or a power cut left behind. */
public final class EarlyFolderTest implements FabricClientGameTest {
	private final List<String> problems = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.special()) return;
		try {
			Path early = Files.createTempDirectory("pneumono-early"), real = Files.createTempDirectory("pneumono-world");
			// After a power cut, a file that was just written can be there without its text, or with zeros instead of it.
			left(early, "1-empty-note", "");
			left(early, "2-zeros", "\0".repeat(40));
			left(early, "3-good-note", real.toString());
			try {
				EarlyFolder.cleanUp(early);
			} catch (RuntimeException e) {
				problems.add("cleaning up stopped: " + e);
			}
			try (var folders = Files.list(early)) {
				List<Path> kept = folders.sorted().toList();
				if (!kept.isEmpty()) problems.add("these stay forever: " + kept);
			}
			if (!Files.exists(real.resolve("3-good-note.txt"))) problems.add("a mod's file did not come into its world");
			for (String name : List.of("1-empty-note.txt", "2-zeros.txt")) {
				if (Files.deleteIfExists(Path.of(name).toAbsolutePath())) problems.add(name + " was moved into the game's folder");
			}
			context.runOnClient(minecraft -> diskIsFull(early, real));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		if (!problems.isEmpty()) throw new AssertionError(String.join("\n", problems));
	}

	/** The note only matters after a crash. When it can't be written, the player still gets the world. */
	private void diskIsFull(Path early, Path real) throws IOException {
		EarlyFolder folder = EarlyFolder.create(early);
		Files.createDirectory(folder.path().resolve("belongs-to.txt"));
		try {
			folder.moveTo(real);
		} catch (Exception e) {
			problems.add("the game would crash because of a note that can't be written: " + e);
		}
		folder.close();
	}

	/** The world of an early server that is gone, with a file that a mod wrote into it. */
	private static void left(Path early, String name, String note) throws IOException {
		Path world = Files.createDirectories(early.resolve(name).resolve("world"));
		Files.writeString(world.resolve(name + ".txt"), "from a mod");
		Files.writeString(early.resolve(name).resolve("belongs-to.txt"), note);
	}
}
