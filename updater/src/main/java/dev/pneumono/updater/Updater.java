package dev.pneumono.updater;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.lang.module.ModuleDescriptor.Version;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prism runs this before every start of the game, in the game's folder. packwiz-installer, which downloads the mods of a pack
 * and keeps them up to date, takes two seconds to find out that there is nothing to do, so this only starts it if there is.
 * It also makes sure that Java's class archive, which makes starts faster, can't keep the game from starting, and neither can an update
 * that was cut off.
 */
public final class Updater {
	/** packwiz-installer writes down what it has installed. */
	private static final String INSTALLED = "packwiz.json";
	/** Fabric Loader keeps the translated game there, and the mods that are inside of other mods. It makes again what is missing. */
	private static final String LOADER_FILES = ".fabric";
	/** The client writes it, see PackNote there. */
	private static final String NOTE = ".pneumono/newest-pack.txt";
	/** Java's class archive and the files next to it, see ClassArchive in the client. */
	private static final String ARCHIVE = ".pneumono/classes.jsa", IN_USE = ".pneumono/classes.in-use", FAILED = ".pneumono/classes.failed";
	/** Which mods Fabric Loader loads besides those in "mods", and the ones for starts without shaders, see OnDemandMod in the client. */
	private static final String MORE_MODS = "config/pneumono-shader-mod.txt", WITHOUT_SHADERS = "no-shader-mod";
	/** Prism adds this to the name of a mod that the player switches off. */
	private static final String OFF = ".disabled";
	/** In the folder of the instance, Prism keeps the version of Fabric Loader there. */
	private static final String INSTANCE = "../mmc-pack.json";
	private static final int TIMEOUT_MILLIS = 10_000;
	private static final Pattern PACK = Pattern.compile("\"packFileHash\":\\{\"type\":\"sha256\",\"value\":\"([0-9a-f]{64})\"}");
	private static final Pattern FILE = Pattern.compile("\"cachedLocation\":\"((?:[^\"\\\\]|\\\\.)*)\"");
	private static final Pattern ESCAPED = Pattern.compile("\\\\(?:u([0-9a-f]{4})|(.))");
	private static final Pattern LOADER = Pattern.compile("\"uid\":\\s*\"net\\.fabricmc\\.fabric-loader\",\\s*\"version\":\\s*\"([^\"]+)\"");
	private static final Pattern PACK_LOADER = Pattern.compile("(?m)^fabric = \"([^\"]+)\"");

	private Updater() {}

	/** The first argument is the pack.toml that describes the newest version. The others start packwiz-installer. */
	public static void main(String[] args) throws IOException, InterruptedException {
		Path game = Path.of("");
		deleteUnwritten(game);
		if (!nothingToDo(game, args[0])) {
			int result = install(args.clone());
			// Then Prism doesn't start the game.
			if (result != 0) System.exit(result);
			keepOff(game);
		}
		chooseMods(game);
		markArchive(game);
	}

	/**
	 * In the 1.21.11 pack, the mod that draws the game depends on whether shaders are on. The client writes that down for the next
	 * start, but nobody did before the first one. A file that was never written to the end would keep Fabric Loader from starting.
	 */
	static void chooseMods(Path game) {
		Path list = game.resolve(MORE_MODS);
		try {
			deleteIfUnwritten(list.toFile());
			if (Files.exists(list) || !Files.isDirectory(game.resolve(WITHOUT_SHADERS))) return;
			Files.createDirectories(list.getParent());
			Files.writeString(list, WITHOUT_SHADERS);
		} catch (IOException e) {
			System.out.println("Could not choose the mods for this start: " + e);
		}
	}

	private static int install(String[] command) throws IOException, InterruptedException {
		command[0] = ProcessHandle.current().info().command().orElse("java");
		for (int i = 1; i < command.length; i++) command[i] = find(command[i]);
		return new ProcessBuilder(command).inheritIO().start().waitFor();
	}

	/**
	 * Java on Windows only gets the letters of its arguments that the system's old character set has, and it takes a ";" in the name
	 * of a jar for the end of the name. If the folder that Prism puts everything in has such a letter in its name, the jars are
	 * still there as seen from the game's folder, which is right inside it.
	 */
	private static String find(String argument) {
		if (!argument.endsWith(".jar") || new File(argument).exists() && !argument.contains(File.pathSeparator)) return argument;
		return "../" + argument.substring(argument.lastIndexOf('/') + 1);
	}

	/**
	 * The coming start uses the archive if there is one, and the client takes the mark away when the game ends well. If the mark is
	 * still there from the last time, the archive may have been the reason, so this start goes without it.
	 */
	static void markArchive(Path game) {
		Path archive = game.resolve(ARCHIVE), inUse = game.resolve(IN_USE);
		try {
			if (!Files.exists(archive)) return;
			if (Files.exists(inUse)) {
				Files.delete(archive);
				Files.write(game.resolve(FAILED), new byte[1], StandardOpenOption.CREATE, StandardOpenOption.APPEND);
				Files.delete(inUse);
			} else {
				Files.createFile(inUse);
			}
		} catch (IOException e) {
			System.out.println("Could not check the class archive: " + e);
		}
	}

	/**
	 * A PC that goes down right after an update leaves files that are empty or end with nothing but zeros. packwiz-installer doesn't
	 * look into mods that it has installed, and gives up on its own list, so the game never started again. It gets what is missing.
	 * The same goes for the jars that Fabric Loader makes at the first start, and after an update: it only looks at their size.
	 */
	static void deleteUnwritten(Path game) {
		Path installed = game.resolve(INSTALLED);
		try {
			deleteIfUnwritten(installed.toFile());
			if (Files.exists(installed)) for (String file : files(Files.readString(installed))) deleteIfUnwritten(game.resolve(file).toFile());
			deleteIfUnwritten(game.resolve(LOADER_FILES).toFile());
		} catch (IOException | RuntimeException e) {
			System.out.println("Could not check what is installed: " + e);
		}
	}

	private static void deleteIfUnwritten(File file) throws IOException {
		File[] inside = file.listFiles();
		if (inside != null) for (File one : inside) deleteIfUnwritten(one);
		if (!file.isFile()) return;
		try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
			byte[] end = new byte[(int) Math.min(in.length(), 16)];
			in.seek(in.length() - end.length);
			in.readFully(end);
			for (byte b : end) if (b != 0) return;
		}
		System.out.println(file + " was never written to the end, so it is replaced");
		Files.delete(file.toPath());
	}

	static boolean nothingToDo(Path game, String pack) {
		try {
			String installed = Files.readString(game.resolve(INSTALLED));
			Matcher version = PACK.matcher(installed);
			if (!version.find() || !isNewest(game, pack, version.group(1))) return false;
			for (String file : files(installed)) if (!Files.exists(game.resolve(file)) && !Files.exists(game.resolve(file + OFF))) return false;
			return true;
		} catch (IOException | RuntimeException e) {
			// packwiz-installer knows what to do about it, or tells the player.
			return false;
		}
	}

	/**
	 * Whether the pack.toml with this checksum is still the newest. If that is on a website, starts don't have to wait for it: the
	 * client looks there while the player plays, and leaves a note for the next start. Only without a note, or if it says that there
	 * is a new version, this looks there itself. If that fails, packwiz-installer would fail too and Prism would not start the game,
	 * but what is installed works without the internet.
	 */
	private static boolean isNewest(Path game, String pack, String installed) throws IOException {
		byte[] newest;
		if (pack.startsWith("http")) {
			Path note = game.resolve(NOTE);
			boolean same = Files.exists(note) && Arrays.equals(Files.readAllBytes(note), installed.getBytes(StandardCharsets.UTF_8));
			// It is good for one start. If the client never gets to leave another one, perhaps an update can repair it.
			Files.deleteIfExists(note);
			if (same) return true;
			HttpURLConnection connection = (HttpURLConnection) URI.create(pack).toURL().openConnection();
			connection.setConnectTimeout(TIMEOUT_MILLIS);
			connection.setReadTimeout(TIMEOUT_MILLIS);
			try (InputStream in = connection.getInputStream()) {
				newest = in.readAllBytes();
			} catch (IOException e) {
				System.out.println("Could not look for an update: " + e);
				return true;
			}
		} else {
			newest = Files.readAllBytes(game.resolve(pack));
		}
		return checksum(newest).equals(installed) && !needsNewerLoader(game, new String(newest, StandardCharsets.UTF_8));
	}

	/**
	 * packwiz-installer asks before it changes Fabric Loader, and installs the mods even if the player says no. They may not start
	 * without the newer loader, so the question has to come back.
	 */
	private static boolean needsNewerLoader(Path game, String pack) throws IOException {
		Path instance = game.resolve(INSTANCE);
		if (!Files.exists(instance)) return false;
		Matcher there = LOADER.matcher(Files.readString(instance)), needed = PACK_LOADER.matcher(pack);
		return there.find() && needed.find() && Version.parse(there.group(1)).compareTo(Version.parse(needed.group(1))) < 0;
	}

	/** To packwiz-installer, a mod that the player switched off is missing, so it downloads it again. Only a new version of the mod is on again. */
	static void keepOff(Path game) {
		try {
			for (String file : files(Files.readString(game.resolve(INSTALLED)))) if (Files.exists(game.resolve(file + OFF))) Files.deleteIfExists(game.resolve(file));
		} catch (IOException | RuntimeException e) {
			System.out.println("Could not keep all mods off that were switched off: " + e);
		}
	}

	private static List<String> files(String installed) {
		return FILE.matcher(installed).results().map(file -> plain(file.group(1))).toList();
	}

	/** Names in JSON have some characters written in another way. */
	private static String plain(String json) {
		return ESCAPED.matcher(json).replaceAll(found -> Matcher.quoteReplacement(found.group(1) == null ? found.group(2) : "" + (char) Integer.parseInt(found.group(1), 16)));
	}

	static String checksum(byte[] bytes) {
		try {
			return String.format("%064x", new BigInteger(1, MessageDigest.getInstance("SHA-256").digest(bytes)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
