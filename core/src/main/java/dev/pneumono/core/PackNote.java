package dev.pneumono.core;

import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * A note about the newest version of the pack that the player installed, for the program in the {@code updater} folder. Prism
 * runs that before every start of the game. With the note it doesn't have to wait for the internet to know if anything is new.
 */
public final class PackNote {
	private static final int TIMEOUT_MILLIS = 10_000;

	private PackNote() {}

	/** @param pack the address of the pack.toml that describes the newest version */
	public static void write(Path game, String pack) throws IOException {
		String newest;
		try {
			HttpURLConnection connection = (HttpURLConnection) URI.create(pack).toURL().openConnection();
			connection.setConnectTimeout(TIMEOUT_MILLIS);
			connection.setReadTimeout(TIMEOUT_MILLIS);
			newest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(connection.getInputStream().readAllBytes()));
		} catch (IOException e) {
			// Without internet there is nothing to download either, so what is installed is as new as it gets.
			newest = JsonParser.parseString(Files.readString(game.resolve("packwiz.json"))).getAsJsonObject().getAsJsonObject("packFileHash").get("value").getAsString();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		Path note = game.resolve(".pneumono/newest-pack.txt");
		Files.createDirectories(note.getParent());
		Files.writeString(note, newest);
	}
}
