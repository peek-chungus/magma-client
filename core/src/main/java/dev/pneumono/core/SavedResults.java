package dev.pneumono.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32C;

/**
 * Keeps results that take long to work out and only depend on their input, so that the next start can read them from one file.
 * Whatever is missing or damaged is worked out again.
 */
public final class SavedResults {
	private static final int MAGIC = 0x504E5231, KEY = 32, ENTRY = KEY + 8;

	private static final class Result {
		final ByteBuffer data;
		final int check;
		boolean used;

		Result(ByteBuffer data, int check) {
			this.data = data;
			this.check = check;
		}
	}

	private final Path file;
	private final int maxBytes;
	private final Map<ByteBuffer, Result> results = new HashMap<>();
	private int hits;

	/** Reads the file if there is one. Results nobody asked for lately are dropped once the file would be larger than maxBytes. */
	public SavedResults(Path file, int maxBytes) {
		this.file = file;
		this.maxBytes = maxBytes;
		try (FileChannel in = FileChannel.open(file)) {
			if (in.size() > maxBytes) return;
			ByteBuffer all = ByteBuffer.allocateDirect((int) in.size());
			while (all.hasRemaining() && in.read(all) >= 0);
			all.flip();
			if (all.remaining() < 4 || all.getInt() != MAGIC) return;
			while (all.remaining() >= ENTRY) {
				byte[] key = new byte[KEY];
				all.get(key);
				int length = all.getInt(), check = all.getInt();
				if (length < 0 || length > all.remaining()) return;
				results.put(ByteBuffer.wrap(key), new Result(all.slice(all.position(), length), check));
				all.position(all.position() + length);
			}
		} catch (IOException e) {
			// The first start, or a file that can't be read. Both mean that nothing is saved yet.
		}
	}

	/** A key for everything that the result depends on. */
	public static ByteBuffer key(String... input) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			for (String part : input) {
				byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
				digest.update(ByteBuffer.allocate(4).putInt(0, bytes.length));
				digest.update(bytes);
			}
			return ByteBuffer.wrap(digest.digest());
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Null if it isn't saved. The buffer is outside the Java heap, and its place in memory can be divided by four. */
	public synchronized ByteBuffer get(ByteBuffer key) {
		Result result = results.get(key);
		if (result == null) return null;
		if (!result.used && check(result.data) != result.check) {
			results.remove(key);
			return null;
		}
		result.used = true;
		hits++;
		return result.data.duplicate();
	}

	public synchronized void put(ByteBuffer key, ByteBuffer data) {
		if (data.remaining() % 4 != 0) throw new IllegalArgumentException("Not a multiple of four: " + data.remaining());
		ByteBuffer copy = ByteBuffer.allocateDirect(data.remaining()).put(data.duplicate()).flip();
		Result result = new Result(copy, check(copy));
		result.used = true;
		results.put(key, result);
	}

	public synchronized int hits() {
		return hits;
	}

	/** Can run on any thread. Two games that save at the same time each write a whole file, and the last one stays. */
	public void save() throws IOException {
		List<ByteBuffer> parts = new ArrayList<>();
		synchronized (this) {
			long bytes = 4;
			parts.add(ByteBuffer.allocate(4).putInt(0, MAGIC));
			for (boolean used : new boolean[]{true, false}) {
				for (var e : results.entrySet()) {
					Result result = e.getValue();
					if (result.used != used || (bytes += ENTRY + result.data.remaining()) > maxBytes) continue;
					parts.add(ByteBuffer.allocate(ENTRY).put(e.getKey().duplicate()).putInt(result.data.remaining()).putInt(result.check).flip());
					parts.add(result.data.duplicate());
				}
			}
		}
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

	private static int check(ByteBuffer data) {
		CRC32C crc = new CRC32C();
		crc.update(data.duplicate());
		return (int) crc.getValue();
	}
}
