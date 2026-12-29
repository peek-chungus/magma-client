package dev.pneumono.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.CRC32C;

/** A number that changes when anything changes that went into it. Not made to stop someone who wants two things to look the same. */
public final class Fingerprint {
	private static final int JAR_END = 0x06054b50, JAR_END_BYTES = 22, MAX_COMMENT = 65535, JAR_ENTRY = 0x02014b50, JAR_ENTRY_BYTES = 46;

	private final CRC32 one = new CRC32();
	private final CRC32C two = new CRC32C();

	public Fingerprint add(ByteBuffer bytes) {
		one.update(bytes.duplicate());
		two.update(bytes.duplicate());
		return this;
	}

	public Fingerprint add(long number) {
		return add(ByteBuffer.allocate(8).putLong(0, number));
	}

	public Fingerprint add(String text) {
		byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		return add(bytes.length).add(ByteBuffer.wrap(bytes));
	}

	public long value() {
		return one.getValue() << 32 | two.getValue();
	}

	/**
	 * Of what is in a jar or a folder. The list at the end of a jar has a checksum of every file in it, so nothing else is read.
	 * The order of the files in a jar and all times make no difference, because some tools write the same jar anew each time.
	 */
	public static long of(Path path) throws IOException {
		if (Files.isDirectory(path)) {
			long sum = 0;
			try (Stream<Path> files = Files.walk(path)) {
				for (Path file : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) sum += ofTimes(path.relativize(file).toString(), file);
			}
			return sum;
		}
		try (FileChannel in = FileChannel.open(path)) {
			long size = in.size();
			ByteBuffer end = read(in, Math.max(0, size - JAR_END_BYTES - MAX_COMMENT), size);
			int at = end.limit() - JAR_END_BYTES;
			while (at >= 0 && end.getInt(at) != JAR_END) at--;
			if (at >= 0) {
				long length = Integer.toUnsignedLong(end.getInt(at + 12)), from = Integer.toUnsignedLong(end.getInt(at + 16));
				if (from + length <= size) return ofList(read(in, from, from + length));
			}
		}
		return ofTimes("", path);
	}

	/** A game's jars have about 50000 files together, so this does as little as it can for each. */
	private static long ofList(ByteBuffer list) throws IOException {
		CRC32 name = new CRC32();
		int end = list.limit();
		long sum = 0;
		for (int at = 0, next; at < end; at = next) {
			if (list.getInt(at) != JAR_ENTRY) throw new IOException("Not the list of a jar");
			int length = Short.toUnsignedInt(list.getShort(at + 28));
			next = at + JAR_ENTRY_BYTES + length + Short.toUnsignedInt(list.getShort(at + 30)) + Short.toUnsignedInt(list.getShort(at + 32));
			name.reset();
			name.update(list.limit(at + JAR_ENTRY_BYTES + length).position(at + JAR_ENTRY_BYTES));
			list.limit(end);
			int check = list.getInt(at + 16), size = list.getInt(at + 24);
			sum += mix(mix(name.getValue() << 32 | Integer.toUnsignedLong(check)) + size);
		}
		return sum;
	}

	/** Spreads every bit of a number over all of it, so that sums don't hide a change. These steps are the ones of SplittableRandom. */
	private static long mix(long x) {
		x = (x ^ x >>> 30) * 0xbf58476d1ce4e5b9L;
		x = (x ^ x >>> 27) * 0x94d049bb133111ebL;
		return x ^ x >>> 31;
	}

	private static long ofTimes(String name, Path file) throws IOException {
		return new Fingerprint().add(name).add(Files.size(file)).add(Files.getLastModifiedTime(file).toMillis()).value();
	}

	private static ByteBuffer read(FileChannel in, long from, long to) throws IOException {
		ByteBuffer bytes = ByteBuffer.allocate(Math.toIntExact(to - from)).order(ByteOrder.LITTLE_ENDIAN);
		while (bytes.hasRemaining() && in.read(bytes, from + bytes.position()) >= 0);
		return bytes.flip();
	}
}
