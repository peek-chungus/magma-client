package dev.pneumono.core;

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

	static int check(ByteBuffer... parts) {
		CRC32C crc = new CRC32C();
		for (ByteBuffer part : parts) crc.update(part.duplicate());
		return (int) crc.getValue();
	}
}
