package dev.pneumono.client.early;

import dev.pneumono.client.PneumonoClient;
import net.minecraft.client.Minecraft;
import net.minecraft.util.DirectoryLock;
import net.minecraft.world.level.storage.LevelStorageSource;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The folder a world has until the player presses Create. The game needs one to start a server, but nothing of the world is
 * written to it: chunks stay in memory. When the player presses Create, everything that remembers this folder is pointed at
 * the one the game made in the saves.
 */
public final class EarlyFolder {
	private static final String WORLD = "world";
	private static final String BELONGS_TO = "belongs-to.txt";

	private final Path folder;
	private final Path world;
	private final LevelStorageSource.LevelStorageAccess access;
	private final List<KeepsWorldFolder> keepers = new CopyOnWriteArrayList<>();
	private volatile boolean touched;
	private Path movedTo;

	private EarlyFolder(Path folder, LevelStorageSource.LevelStorageAccess access) {
		this.folder = folder;
		this.world = folder.resolve(WORLD);
		this.access = access;
	}

	static EarlyFolder create(Path parent) throws IOException {
		Minecraft minecraft = Minecraft.getInstance();
		Path folder = parent.resolve(Long.toString(System.nanoTime()));
		LevelStorageSource source = new LevelStorageSource(folder, folder.resolve("backups"), minecraft.directoryValidator(), minecraft.getFixerUpper());
		return new EarlyFolder(folder, source.createAccess(WORLD));
	}

	/**
	 * Called by everything that is about to remember a path inside a world's folder. Returns the folder if it is one of these,
	 * and then the path will move.
	 */
	public static EarlyFolder track(KeepsWorldFolder keeper, Path path) {
		if (!(Thread.currentThread() instanceof EarlyWorldThread thread)) return null;
		EarlyFolder folder = thread.folder();
		if (folder == null || !path.startsWith(folder.world)) return null;
		folder.keepers.add(keeper);
		return folder;
	}

	LevelStorageSource.LevelStorageAccess access() {
		return access;
	}

	Path path() {
		return folder;
	}

	/** A chunk file was opened or a chunk saved, although nothing should do that yet. The world is not safe to use then. */
	public void touch() {
		touched = true;
	}

	boolean touched() {
		return touched;
	}

	/** Points everything at the world's real folder. Runs on the server thread. */
	void moveTo(Path real) {
		try {
			Files.writeString(folder.resolve(BELONGS_TO), real.toAbsolutePath().toString());
		} catch (IOException e) {
			// That is only for after a crash. With a full disk, the game goes on as well.
			PneumonoClient.LOGGER.warn("Could not write down that {} is the world's folder now", real, e);
		}
		movedTo = real;
		for (KeepsWorldFolder keeper : keepers) keeper.pneumono$worldMoved(path -> real.resolve(world.relativize(path)));
	}

	/** Called once the server has stopped. Mods may have kept the early path and written there, so their files move to the world. */
	void close() {
		keepers.clear();
		access.safeClose();
		clear(folder, movedTo);
	}

	/** Deletes folders that a crash left behind, after moving mods' files to the world they belong to. */
	static void cleanUp(Path parent) {
		if (!Files.isDirectory(parent)) return;
		try (var folders = Files.list(parent)) {
			for (Path folder : folders.toList()) {
				if (Files.isDirectory(folder.resolve(WORLD)) && DirectoryLock.isLocked(folder.resolve(WORLD))) continue;
				clear(folder, owner(folder.resolve(BELONGS_TO)));
			}
		} catch (IOException e) {
			PneumonoClient.LOGGER.warn("Could not clean up {}", parent, e);
		}
	}

	/** The world that a left-over folder belongs to, or null. After a power cut, the note may be empty or full of zeros. */
	private static Path owner(Path note) {
		try {
			Path real = Files.isRegularFile(note) ? Path.of(Files.readString(note)) : null;
			return real != null && real.isAbsolute() && Files.isDirectory(real) ? real : null;
		} catch (IOException | InvalidPathException e) {
			return null;
		}
	}

	private static void clear(Path folder, Path real) {
		try {
			if (real != null) moveFiles(folder.resolve(WORLD), real);
			Files.walkFileTree(folder, new SimpleFileVisitor<>() {
				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
					Files.delete(file);
					return FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult postVisitDirectory(Path directory, IOException error) throws IOException {
					Files.delete(directory);
					return FileVisitResult.CONTINUE;
				}
			});
		} catch (IOException e) {
			PneumonoClient.LOGGER.warn("Could not clean up {}", folder, e);
		}
	}

	private static void moveFiles(Path from, Path to) throws IOException {
		if (!Files.isDirectory(from)) return;
		Files.walkFileTree(from, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
				Path target = to.resolve(from.relativize(file));
				if (Files.exists(target)) return FileVisitResult.CONTINUE;
				Files.createDirectories(target.getParent());
				Files.move(file, target);
				PneumonoClient.LOGGER.info("Moved {} into the world it belongs to", target.getFileName());
				return FileVisitResult.CONTINUE;
			}
		});
	}
}
