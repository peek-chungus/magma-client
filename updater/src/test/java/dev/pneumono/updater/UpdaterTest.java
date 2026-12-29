package dev.pneumono.updater;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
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
		Files.writeString(game.resolve("mods/one-1.0+mc1.21.11.jar"), "one");
		Files.writeString(game.resolve("mods/It's & two.jar"), "two\0\0");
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

	/** A PC that goes down while Windows still has the files in memory. */
	@Test void updateThatWasCutOff() throws IOException {
		Path one = game.resolve("mods/one-1.0+mc1.21.11.jar"), two = game.resolve("mods/It's & two.jar"), installed = game.resolve("packwiz.json");
		Updater.deleteUnwritten(game);
		assertTrue(Files.exists(one) && Files.exists(two) && Files.exists(installed), "all of them are fine");
		Files.write(one, Arrays.copyOf(new byte[] {'P', 'K', 3, 4}, 5000));
		Files.write(two, new byte[0]);
		Updater.deleteUnwritten(game);
		assertFalse(Files.exists(one) || Files.exists(two));
		assertFalse(Updater.nothingToDo(game, "../feed/pack.toml"));
		Files.write(installed, new byte[400]);
		Updater.deleteUnwritten(game);
		assertFalse(Files.exists(installed));
		Updater.deleteUnwritten(game);
	}

	@Test void modsForStartsWithoutShaders() throws IOException {
		Path list = game.resolve("config/pneumono-shader-mod.txt");
		Updater.chooseMods(game);
		assertFalse(Files.exists(list), "this pack has none");
		Files.createDirectory(game.resolve("no-shader-mod"));
		Updater.chooseMods(game);
		assertEquals("no-shader-mod", Files.readString(list));
		Files.writeString(list, "shader-mod");
		Updater.chooseMods(game);
		assertEquals("shader-mod", Files.readString(list), "the client decides");
		Files.write(list, new byte[10]);
		Updater.chooseMods(game);
		assertEquals("no-shader-mod", Files.readString(list), "it was never written to the end");
	}

	/** Fabric Loader only looks at the size of the jars that it made at an earlier start. */
	@Test void firstStartThatWasCutOff() throws IOException {
		Path mods = Files.createDirectories(game.resolve(".fabric/processedMods")), good = mods.resolve("good.jar"), bad = mods.resolve("bad.jar");
		Path minecraft = Files.createDirectories(game.resolve(".fabric/remappedJars/minecraft-1.21.11")).resolve("client-intermediary.jar");
		Files.writeString(good, "a jar");
		Files.write(bad, new byte[300]);
		Files.write(minecraft, Arrays.copyOf(new byte[] {'P', 'K', 3, 4}, 70_000));
		Updater.deleteUnwritten(game);
		assertTrue(Files.exists(good) && Files.exists(game.resolve("packwiz.json")));
		assertFalse(Files.exists(bad) || Files.exists(minecraft));
	}

	/** In Prism, every mod has a switch. */
	@Test void modThatIsSwitchedOffStaysOff() throws IOException {
		Path one = game.resolve("mods/one-1.0+mc1.21.11.jar"), two = game.resolve("mods/It's & two.jar"), off = game.resolve("mods/It's & two.jar.disabled");
		Files.move(two, off);
		assertTrue(Updater.nothingToDo(game, "../feed/pack.toml"));
		// A new version of the pack is there, and packwiz-installer brings back what it misses.
		Files.writeString(two, "");
		Updater.keepOff(game);
		assertTrue(Files.exists(one) && Files.exists(off));
		assertFalse(Files.exists(two));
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
		AtomicReference<String> newest = new AtomicReference<>(PACK);
		AtomicInteger asked = new AtomicInteger();
		HttpServer website = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		website.createContext("/pack.toml", exchange -> {
			asked.incrementAndGet();
			byte[] answer = newest.get().getBytes();
			exchange.sendResponseHeaders(200, answer.length);
			exchange.getResponseBody().write(answer);
			exchange.close();
		});
		website.start();
		String pack = "http://localhost:" + website.getAddress().getPort() + "/pack.toml";
		Path note = Files.createDirectories(game.resolve(".pneumono")).resolve("newest-pack.txt");
		try {
			Files.writeString(note, Updater.checksum(PACK.getBytes()));
			assertTrue(Updater.nothingToDo(game, pack));
			assertEquals(0, asked.get(), "the note is enough");
			assertTrue(Updater.nothingToDo(game, pack), "the client did not get far enough to leave another note");
			assertEquals(1, asked.get());
			newest.set("a new version");
			assertFalse(Updater.nothingToDo(game, pack));
			Files.writeString(note, Updater.checksum("a new version".getBytes()));
			assertFalse(Updater.nothingToDo(game, pack));
		} finally {
			website.stop(0);
		}
	}

	/** For a newer Fabric Loader, packwiz-installer asks the player first. After "Continue anyways" the mods are new and the loader is not. */
	@Test void asksAgainIfTheLoaderIsTooOld() throws IOException {
		String pack = PACK + "\n[versions]\nfabric = \"0.21.0\"\nminecraft = \"1.21.11\"\n";
		Files.writeString(dir.resolve("feed/pack.toml"), pack);
		Files.writeString(game.resolve("packwiz.json"), Files.readString(game.resolve("packwiz.json")).replace(Updater.checksum(PACK.getBytes()), Updater.checksum(pack.getBytes())));
		assertTrue(Updater.nothingToDo(game, "../feed/pack.toml"), "a launcher that has no such file");
		loader("0.20.1");
		assertFalse(Updater.nothingToDo(game, "../feed/pack.toml"));
		loader("0.21.0");
		assertTrue(Updater.nothingToDo(game, "../feed/pack.toml"));
		loader("0.100.0");
		assertTrue(Updater.nothingToDo(game, "../feed/pack.toml"), "the player wanted a newer one");
	}

	private void loader(String version) throws IOException {
		Files.writeString(dir.resolve("mmc-pack.json"), """
				{
				    "components": [
				        {
				            "important": true,
				            "uid": "net.minecraft",
				            "version": "1.21.11"
				        },
				        {
				            "cachedVersion": "%1$s",
				            "uid": "net.fabricmc.fabric-loader",
				            "version": "%1$s"
				        }
				    ],
				    "formatVersion": 1
				}
				""".formatted(version));
	}

	/** packwiz-installer ends with an error then, and Prism doesn't start the game after that. */
	@Test void withoutInternet() throws IOException {
		String pack = "http://localhost:1/pack.toml";
		assertTrue(Updater.nothingToDo(game, pack), "after a crash, or a game that was closed before the client could look");
		Path note = Files.createDirectories(game.resolve(".pneumono")).resolve("newest-pack.txt");
		Files.writeString(note, Updater.checksum("a new version".getBytes()));
		assertTrue(Updater.nothingToDo(game, pack), "a new version, but no way to get it");
		Files.delete(game.resolve("mods/It's & two.jar"));
		assertFalse(Updater.nothingToDo(game, pack), "an update that broke off");
	}

	/** Java on Windows reads a letter that the system's old character set doesn't have as "?", so it doesn't get the real name of a folder with one. */
	@Test void findsTheInstallerInAFolderWithAnyName() throws IOException, InterruptedException {
		installs("PvP", "PvP");
		installs("PvP 2", "PvP ?");
		// Between two jars, there is one of these.
		installs("PvP" + File.pathSeparator + " 3", "PvP" + File.pathSeparator + " 3");
	}

	private void installs(String name, String asJavaReadsIt) throws IOException, InterruptedException {
		Path inside = Files.createDirectories(dir.resolve(name).resolve("minecraft"));
		Manifest manifest = new Manifest();
		manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
		manifest.getMainAttributes().putValue("Main-Class", Installer.class.getName());
		manifest.getMainAttributes().putValue("Class-Path", Installer.class.getProtectionDomain().getCodeSource().getLocation().toString());
		new JarOutputStream(Files.newOutputStream(dir.resolve(name).resolve("installer.jar")), manifest).close();
		Process updater = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(), "-cp", System.getProperty("java.class.path"),
				Updater.class.getName(), "../feed/pack.toml", "-jar", dir + "/" + asJavaReadsIt + "/installer.jar", "--title", "A pack").directory(inside.toFile()).inheritIO().start();
		assertEquals(0, updater.waitFor(), name);
		assertEquals("[--title, A pack]", Files.readString(inside.resolve("installed")));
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
