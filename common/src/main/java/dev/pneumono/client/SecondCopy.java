package dev.pneumono.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.pneumono.client.platform.Game;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Fabric runs the newest of several versions of a mod. If two jars of this client say that they are the same version, it takes
 * one of them without a word, and that can be the older one. So the player gets a note.
 */
public final class SecondCopy {
	private static final String ID = "pneumono";
	private static boolean looked;

	private SecondCopy() {}

	static void tick() {
		if (looked || Game.loading()) return;
		looked = true;
		ModContainer own = FabricLoader.getInstance().getModContainer(ID).orElseThrow();
		if (own.getOrigin().getKind() != ModOrigin.Kind.PATH) return;
		Path running = own.getOrigin().getPaths().getFirst();
		if (!Files.isRegularFile(running)) return;
		Thread.ofPlatform().daemon().priority(Thread.MIN_PRIORITY).name("pneumono second copy").start(() -> {
			List<String> others = others(running, own.getMetadata().getVersion().getFriendlyString());
			if (!others.isEmpty()) Minecraft.getInstance().execute(() -> warn(running, others));
		});
	}

	public static void warn(Path running, List<String> others) {
		PneumonoClient.LOGGER.warn("Running {}, but the same version is also in {}", running, others);
		Game.showNote("Two copies of the client", "The mods folder has " + running.getFileName() + " and " + String.join(", ", others) + ". Keep only the one you downloaded last.");
	}

	/** The other jars with this version of the client. Only looks into those with its name, because opening every mod takes time. */
	public static List<String> others(Path running, String version) {
		List<String> found = new ArrayList<>();
		try (DirectoryStream<Path> jars = Files.newDirectoryStream(running.toAbsolutePath().getParent(), ID + "*.jar")) {
			for (Path jar : jars) if (!Files.isSameFile(jar, running) && version.equals(version(jar))) found.add(jar.getFileName().toString());
		} catch (IOException | RuntimeException e) {
			PneumonoClient.LOGGER.info("Could not look for a second copy: {}", e.toString());
		}
		return found;
	}

	/** Null if it is another mod, or not a mod at all. */
	private static String version(Path jar) {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry entry = zip.getEntry("fabric.mod.json");
			if (entry == null) return null;
			try (Reader in = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
				JsonObject mod = JsonParser.parseReader(in).getAsJsonObject();
				return ID.equals(mod.get("id").getAsString()) ? mod.get("version").getAsString() : null;
			}
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}
}
