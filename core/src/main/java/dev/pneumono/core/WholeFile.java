package dev.pneumono.core;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.zip.CRC32C;

/** Files that are read and written in one piece. Whoever reads one finds the old or the new contents, never half of them. */
final class WholeFile {
	private WholeFile() {}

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
			try {
				Files.move(fresh, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(fresh);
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
