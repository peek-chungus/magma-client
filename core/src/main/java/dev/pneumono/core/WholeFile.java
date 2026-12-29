package dev.pneumono.core;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import java.util.zip.CRC32C;

/** Files that are read and written in one piece. Whoever reads one finds the old or the new contents, never half of them. */
public final class WholeFile {
	private static final int MOST_TRIES = 10;

	private WholeFile() {}

	/**
	 * For what the player made. The new file is on the disk before it takes the place of the old one. Without that, Windows could
	 * keep neither of them if the computer goes down in the next seconds, only a file full of zeros.
	 */
	public static void save(Path file, String text) throws IOException {
		Files.createDirectories(file.toAbsolutePath().getParent());
		Path fresh = file.resolveSibling(file.getFileName() + ".tmp");
		try {
			try (FileChannel out = FileChannel.open(fresh, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
				ByteBuffer bytes = StandardCharsets.UTF_8.encode(text);
				while (bytes.hasRemaining()) out.write(bytes);
				out.force(true);
			}
			replace(file, fresh);
		} finally {
			Files.deleteIfExists(fresh);
		}
	}

	/** The buffer is outside the Java heap. */
	static ByteBuffer read(Path file, int maxBytes) throws IOException {
		try (FileChannel in = FileChannel.open(file)) {
			if (in.size() > maxBytes) throw new IOException(file + " is too large");
			ByteBuffer all = ByteBuffer.allocateDirect((int) in.size());
			while (all.hasRemaining() && in.read(all) >= 0);
			return all.flip();
		}
	}

	/** If two games write at the same time, each writes a whole file, and the last one stays. */
	static void write(Path file, List<ByteBuffer> parts) throws IOException {
		Files.createDirectories(file.getParent());
		deleteOldParts(file);
		Path fresh = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
		try {
			try (FileChannel out = FileChannel.open(fresh, StandardOpenOption.WRITE)) {
				for (ByteBuffer part : parts) while (part.hasRemaining()) out.write(part);
			}
			replace(file, fresh);
		} finally {
			Files.deleteIfExists(fresh);
		}
	}

	/** Windows doesn't replace a file while another program has it open, like a virus scanner or a backup. Mostly that is over in a moment. */
	private static void replace(Path file, Path fresh) throws IOException {
		for (int tries = 1; ; tries++) {
			try {
				Files.move(fresh, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
				return;
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
				return;
			} catch (FileSystemException e) {
				if (tries == MOST_TRIES) throw e;
				LockSupport.parkNanos(20_000_000);
			}
		}
	}

	/** A game that is killed while it writes leaves a part of the file behind. One that is younger than this can belong to a game that still writes it. */
	private static void deleteOldParts(Path file) {
		File[] parts = file.getParent().toFile().listFiles((folder, name) -> name.startsWith(file.getFileName().toString()) && name.endsWith(".tmp"));
		if (parts != null) for (File part : parts) if (part.lastModified() < System.currentTimeMillis() - 600_000) part.delete();
	}

	static int check(ByteBuffer... parts) {
		CRC32C crc = new CRC32C();
		for (ByteBuffer part : parts) crc.update(part.duplicate());
		return (int) crc.getValue();
	}
}
