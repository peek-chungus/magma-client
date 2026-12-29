package dev.pneumono.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class FingerprintTest {
	@TempDir Path dir;

	private Path jar(String name, String text, String comment, long time, boolean backwards) throws IOException {
		Path jar = dir.resolve(name);
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
			out.setComment(comment);
			for (int n = 0; n < 2000; n++) {
				int i = backwards ? 1999 - n : n;
				ZipEntry entry = new ZipEntry("folder/File" + i + ".class");
				entry.setLastModifiedTime(FileTime.fromMillis(time + n * 5000L));
				out.putNextEntry(entry);
				out.write((i == 1234 ? text : "file " + i).getBytes(StandardCharsets.UTF_8));
			}
		}
		return jar;
	}

	private Path jar(String name, String text) throws IOException {
		return jar(name, text, "", 1_000_000_000_000L, false);
	}

	@Test void onlyTheContentsOfAJarCount() throws IOException {
		long before = Fingerprint.of(jar("one.jar", "before"));
		assertEquals(before, Fingerprint.of(jar("same.jar", "before")));
		assertEquals(before, Fingerprint.of(jar("later.jar", "before", "", 1_700_000_000_000L, false)));
		assertEquals(before, Fingerprint.of(jar("backwards.jar", "before", "", 1_000_000_000_000L, true)));
		assertNotEquals(before, Fingerprint.of(jar("changed.jar", "after!")));
		assertNotEquals(before, Fingerprint.of(jar("longer.jar", "before ")));
	}

	@Test void namesInAJarCount() throws IOException {
		Path one = dir.resolve("one.jar"), other = dir.resolve("other.jar");
		for (Path jar : new Path[]{one, other}) {
			try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
				for (String name : new String[]{"a", "b"}) {
					out.putNextEntry(new ZipEntry(name));
					// The same two files with their names swapped.
					out.write(name.equals("a") == (jar == one) ? 1 : 2);
				}
			}
		}
		assertNotEquals(Fingerprint.of(one), Fingerprint.of(other));
	}

	@Test void aCommentAtTheEndIsNoProblem() throws IOException {
		String comment = "x".repeat(60_000);
		assertEquals(Fingerprint.of(jar("plain.jar", "before")), Fingerprint.of(jar("one.jar", "before", comment, 5_000_000_000L, false)));
		assertNotEquals(Fingerprint.of(jar("one.jar", "before", comment, 5_000_000_000L, false)), Fingerprint.of(jar("two.jar", "after!", comment, 5_000_000_000L, false)));
	}

	@Test void otherFilesAndFoldersCountByTheirTimes() throws IOException {
		Path folder = Files.createDirectories(dir.resolve("folder/inside")).getParent(), file = folder.resolve("inside/file.txt");
		Files.writeString(file, "text");
		Files.setLastModifiedTime(file, FileTime.fromMillis(5000));
		long folderBefore = Fingerprint.of(folder), fileBefore = Fingerprint.of(file);
		assertEquals(folderBefore, Fingerprint.of(folder));
		Files.setLastModifiedTime(file, FileTime.fromMillis(6000));
		assertNotEquals(folderBefore, Fingerprint.of(folder));
		assertNotEquals(fileBefore, Fingerprint.of(file));
		Files.setLastModifiedTime(file, FileTime.fromMillis(5000));
		assertEquals(folderBefore, Fingerprint.of(folder));
		Files.move(file, folder.resolve("inside/other.txt"));
		assertNotEquals(folderBefore, Fingerprint.of(folder));
		assertEquals(Fingerprint.of(Files.createDirectory(dir.resolve("empty"))), Fingerprint.of(Files.createDirectory(dir.resolve("empty2"))));
		Files.createFile(dir.resolve("nothing"));
		Fingerprint.of(dir.resolve("nothing"));
	}

	@Test void partsStayApart() {
		assertNotEquals(new Fingerprint().add("ab").add("c").value(), new Fingerprint().add("a").add("bc").value());
		assertNotEquals(new Fingerprint().add("a").value(), new Fingerprint().add("a").add("").value());
		assertNotEquals(new Fingerprint().add(1).value(), new Fingerprint().add(2).value());
		assertEquals(new Fingerprint().add("a").add(7).value(), new Fingerprint().add("a").add(7).value());
	}
}
