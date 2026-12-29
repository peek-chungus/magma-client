package dev.pneumono.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Results of one start of the game that only make sense together, kept for later starts. A start gets all of them or none:
 * none if the file is damaged, or if anything changed that the results depend on, which the fingerprint tells.
 *
 * <p>While a game uses the set, the file has another name. A game that ends badly leaves it like that, in case the set was the
 * reason, and the next start does without. If that happens again with the next set, there is no third one until the fingerprint
 * changes.
 */
public final class SavedSet {
	private static final int MAGIC = 0x504E5331, HEADER = 16, MAX_BYTES = 256 << 20, TRIES = 2;

	private final Path file, inUse, failed;
	private Map<String, ByteBuffer> results = Map.of();
	private long madeWith;

	public SavedSet(Path file) {
		this.file = file;
		inUse = file.resolveSibling(file.getFileName() + ".in-use");
		failed = file.resolveSibling(file.getFileName() + ".failed");
	}

	/** Reads the file, before take() so that it can happen on another thread. */
	public void read() {
		try {
			ByteBuffer all = WholeFile.read(file, MAX_BYTES);
			if (all.getInt() != MAGIC || all.getInt() != WholeFile.check(all)) return;
			long fingerprint = all.getLong();
			Map<String, ByteBuffer> found = new HashMap<>();
			while (all.hasRemaining()) {
				byte[] name = new byte[all.getInt()];
				all.get(name);
				int length = all.getInt();
				found.put(new String(name, StandardCharsets.UTF_8), all.slice(all.position(), length));
				all.position(all.position() + length);
			}
			madeWith = fingerprint;
			results = found;
		} catch (IOException | RuntimeException e) {
			// There is no file yet, or it can't be read. Both mean that there are no results.
		}
	}

	/** Whether this start can use the results. If so, it has to give them back when the game ends well. */
	public boolean take(long fingerprint) {
		try {
			if (Files.exists(inUse)) fail(fingerprint(inUse), "The last game that used them did not end well");
			if (results.isEmpty() || madeWith != fingerprint || failures(fingerprint) >= TRIES) return false;
			Files.move(file, inUse, StandardCopyOption.REPLACE_EXISTING);
			return true;
		} catch (IOException e) {
			return false;
		}
	}

	public void giveBack() throws IOException {
		Files.deleteIfExists(failed);
		Files.move(inUse, file, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Something went wrong with a set or while making one. */
	public void fail(long fingerprint, String reason) throws IOException {
		ByteBuffer header = ByteBuffer.allocate(12).putLong(fingerprint).putInt(failures(fingerprint) + 1).flip();
		WholeFile.write(failed, List.of(header, StandardCharsets.UTF_8.encode(reason)));
		Files.deleteIfExists(inUse);
	}

	/** Why the last set with this fingerprint was no good, or null. For the log. */
	public String failure(long fingerprint) {
		try {
			ByteBuffer last = WholeFile.read(failed, 1 << 16);
			return last.remaining() >= 12 && last.getLong() == fingerprint ? StandardCharsets.UTF_8.decode(last.position(12)).toString() : null;
		} catch (IOException e) {
			return null;
		}
	}

	/** Null if there is none. The buffer is outside the Java heap. */
	public ByteBuffer get(String name) {
		ByteBuffer result = results.get(name);
		return result == null ? null : result.duplicate();
	}

	public boolean has(String name) {
		return results.containsKey(name);
	}

	/** Whether these results are for this fingerprint, from the file or because they were just saved. */
	public boolean fits(long fingerprint) {
		return madeWith == fingerprint && !results.isEmpty();
	}

	public Set<String> names() {
		return results.keySet();
	}

	public int size() {
		return results.size();
	}

	/** Whether it makes sense to save a set with this fingerprint. */
	public boolean wanted(long fingerprint) {
		return failures(fingerprint) < TRIES && (madeWith != fingerprint || !Files.exists(file));
	}

	public void save(long fingerprint, Map<String, byte[]> results) throws IOException {
		List<ByteBuffer> parts = new ArrayList<>();
		parts.add(ByteBuffer.allocate(8).putLong(0, fingerprint));
		results.forEach((name, result) -> {
			byte[] bytes = name.getBytes(StandardCharsets.UTF_8);
			parts.add(ByteBuffer.allocate(8 + bytes.length).putInt(bytes.length).put(bytes).putInt(result.length).flip());
			parts.add(ByteBuffer.wrap(result));
		});
		parts.addFirst(ByteBuffer.allocate(8).putInt(MAGIC).putInt(WholeFile.check(parts.toArray(ByteBuffer[]::new))).flip());
		WholeFile.write(file, parts);
		Map<String, ByteBuffer> saved = new HashMap<>();
		results.forEach((name, result) -> saved.put(name, ByteBuffer.wrap(result)));
		madeWith = fingerprint;
		this.results = saved;
	}

	/** Zero if the file is damaged. */
	private static long fingerprint(Path file) throws IOException {
		try (FileChannel in = FileChannel.open(file)) {
			ByteBuffer header = ByteBuffer.allocate(HEADER);
			while (header.hasRemaining()) if (in.read(header) < 0) return 0;
			return header.getLong(8);
		}
	}

	private int failures(long fingerprint) {
		try {
			ByteBuffer last = WholeFile.read(failed, 1 << 16);
			return last.remaining() >= 12 && last.getLong() == fingerprint ? last.getInt() : 0;
		} catch (IOException e) {
			return 0;
		}
	}
}
