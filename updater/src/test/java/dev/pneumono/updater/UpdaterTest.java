package dev.pneumono.updater;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.*;

class UpdaterTest {
	private static final String PACK = "name = \"A pack\"\n";

	@TempDir Path dir;
	private Path game;

	/** What packwiz-installer leaves behind, with the characters it writes in another way. */
	@BeforeEach void install() throws IOException {
		game = Files.createDirectories(dir.resolve("minecraft/mods")).getParent();
		Files.createDirectories(dir.resolve("feed"));
		Files.writeString(dir.resolve("feed/pack.toml"), PACK);
		Files.writeString(game.resolve("mods/one-1.0+mc1.21.11.jar"), "");
		Files.writeString(game.resolve("mods/It's & two.jar"), "");
		Files.writeString(game.resolve("packwiz.json"), """
				{"packFileHash":{"type":"sha256","value":"%s"},"indexFileHash":{"type":"sha256","value":"aa42"},"cachedFiles":{\
				"mods/one.pw.toml":{"hash":{"type":"sha256","value":"fe"},"cachedLocation":"mods/one-1.0+mc1.21.11.jar","optionValue":true},\
				"mods/two.pw.toml":{"cachedLocation":"mods/It\\u0027s \\u0026 two.jar","optionValue":true}},"cachedSide":"client"}""".formatted(Updater.checksum(PACK.getBytes())));
	}

	@Test void skipsWhatIsInstalled() {
		assertTrue(Updater.nothingToDo(game, "../feed/pack.toml"));
		assertTrue(Updater.nothingToDo(game, "../feed/pack.toml"), "every time");
	}

	@Test void firstStartAndNewVersion() throws IOException {
		Files.writeString(dir.resolve("feed/pack.toml"), PACK + "version = \"2\"\n");
		assertFalse(Updater.nothingToDo(game, "../feed/pack.toml"));
		Files.writeString(dir.resolve("feed/pack.toml"), PACK);
		assertTrue(Updater.nothingToDo(game, "../feed/pack.toml"));
		Files.delete(game.resolve("packwiz.json"));
		assertFalse(Updater.nothingToDo(game, "../feed/pack.toml"));
	}

	@Test void missingModComesBack() throws IOException {
		Files.delete(game.resolve("mods/It's & two.jar"));
		assertFalse(Updater.nothingToDo(game, "../feed/pack.toml"));
	}

	@Test void trouble() throws IOException {
		assertFalse(Updater.nothingToDo(game, "../feed/nothing.toml"));
		Files.writeString(game.resolve("packwiz.json"), "{");
		assertFalse(Updater.nothingToDo(game, "../feed/pack.toml"));
		Files.write(game.resolve("packwiz.json"), new byte[] {(byte) 0xff, (byte) 0xfe});
		assertFalse(Updater.nothingToDo(game, "../feed/pack.toml"));
	}

	@Test void archiveOfAGameThatEndedBadly() throws IOException {
		Path folder = Files.createDirectories(game.resolve(".pneumono")), archive = folder.resolve("classes.jsa"), inUse = folder.resolve("classes.in-use"), failed = folder.resolve("classes.failed");
		Updater.markArchive(game);
		assertFalse(Files.exists(inUse), "there is no archive");
		Files.writeString(archive, "");
		Updater.markArchive(game);
		assertTrue(Files.exists(archive) && Files.exists(inUse));
		// The game crashes.
		Updater.markArchive(game);
		assertFalse(Files.exists(archive) || Files.exists(inUse));
		assertEquals(1, Files.size(failed));
		// The next one ends well and has an archive made again, but that crashes too.
		Files.writeString(archive, "");
		Updater.markArchive(game);
		Updater.markArchive(game);
		assertEquals(2, Files.size(failed));
	}

	/** The client looks on the website and leaves a note, which is good for one start. */
	@Test void onAWebsite() throws IOException {
		String pack = "https://example.com/pack.toml";
		assertFalse(Updater.nothingToDo(game, pack));
		Path note = Files.createDirectories(game.resolve(".pneumono")).resolve("newest-pack.txt");
		Files.writeString(note, Updater.checksum(PACK.getBytes()));
		assertTrue(Updater.nothingToDo(game, pack));
		assertFalse(Updater.nothingToDo(game, pack), "the client did not get far enough to leave another note");
		Files.writeString(note, Updater.checksum("a new version".getBytes()));
		assertFalse(Updater.nothingToDo(game, pack));
	}

	/** Java on Windows reads a letter that the system's old character set doesn't have as "?", so it doesn't get the real name of a folder with one. */
	@Test void findsTheInstallerInAFolderWithAnyName() throws IOException, InterruptedException {
		Manifest manifest = new Manifest();
		manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
		manifest.getMainAttributes().putValue("Main-Class", Installer.class.getName());
		manifest.getMainAttributes().putValue("Class-Path", Installer.class.getProtectionDomain().getCodeSource().getLocation().toString());
		new JarOutputStream(Files.newOutputStream(dir.resolve("installer.jar")), manifest).close();
		Files.delete(game.resolve("packwiz.json"));
		for (String folder : List.of(dir.toString(), dir.resolveSibling("PvP ?").toString())) {
			Process updater = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(), "-cp", System.getProperty("java.class.path"),
					Updater.class.getName(), "../feed/pack.toml", "-jar", folder + "/installer.jar", "--title", "A pack").directory(game.toFile()).inheritIO().start();
			assertEquals(0, updater.waitFor(), folder);
			assertEquals("[--title, A pack]", Files.readString(game.resolve("installed")));
			Files.delete(game.resolve("installed"));
		}
	}

	/** Instead of packwiz-installer. */
	static final class Installer {
		public static void main(String[] args) throws IOException {
			Files.writeString(Path.of("installed"), Arrays.toString(args));
		}
	}

	@Test void checksums() {
		assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Updater.checksum(new byte[0]));
		// This one starts with a zero.
		assertEquals("0b918943df0962bc7a1824c0555a389347b4febdc7cf9d1254406d80ce44e3f9", Updater.checksum("39".getBytes()));
	}
}
