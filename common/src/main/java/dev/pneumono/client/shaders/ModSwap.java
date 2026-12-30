package dev.pneumono.client.shaders;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.pneumono.core.OnDemandMod;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.ModDependency;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Looks ahead to a start with other mods. If a mod that the player added needs one that goes away, or refuses one that comes, Fabric
 * Loader stops that start before the client can take anything back, and every start after it.
 */
final class ModSwap {
	private ModSwap() {}

	/**
	 * A player can add a mod that needs Sodium while shaders are on. Then the next start keeps the mods that came with shaders, also if
	 * those are off by then. Returns the name of such a mod, or null if the start without shaders works.
	 */
	static String loadWithoutShaders(OnDemandMod nextStart) throws IOException {
		FabricLoader loader = FabricLoader.getInstance();
		boolean back = (loader.isModLoaded("iris") || loader.isModLoaded("beryl")) && !nextStart.jarsOtherwise().isEmpty();
		String clash = back ? clash(nextStart.jarsOtherwise(), nextStart.jars()) : null;
		nextStart.loadNext(clash != null);
		return clash;
	}

	/** The name of a loaded mod that would stop the next start, or null. */
	static String clash(List<Path> comingJars, List<Path> leavingJars) {
		Map<String, Version> coming = mods(comingJars), leaving = mods(leavingJars);
		leaving.keySet().removeAll(coming.keySet());
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			if (leaves(mod, leaving)) continue;
			for (ModDependency rule : mod.getMetadata().getDependencies()) {
				String other = rule.getModId();
				boolean stops = switch (rule.getKind()) {
					case DEPENDS -> leaving.containsKey(other);
					case BREAKS -> coming.containsKey(other) && rule.matches(coming.get(other));
					default -> false;
				};
				if (stops) return mod.getMetadata().getName();
			}
		}
		return null;
	}

	/** Mods can bring others inside their jar, which go with them. */
	private static boolean leaves(ModContainer mod, Map<String, Version> leaving) {
		return leaving.containsKey(mod.getMetadata().getId()) || mod.getContainingMod().map(outer -> leaves(outer, leaving)).orElse(false);
	}

	/** What the jars are, without loading them. One that can't be read is left out, since Fabric Loader has the last word anyway. */
	private static Map<String, Version> mods(List<Path> jars) {
		Map<String, Version> mods = new HashMap<>();
		for (Path jar : jars) {
			try (ZipFile zip = new ZipFile(jar.toFile())) {
				ZipEntry entry = zip.getEntry("fabric.mod.json");
				if (entry == null) continue;
				try (Reader in = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
					JsonObject about = JsonParser.parseReader(in).getAsJsonObject();
					Version version = Version.parse(about.get("version").getAsString());
					mods.put(about.get("id").getAsString(), version);
					if (about.has("provides")) for (JsonElement also : about.getAsJsonArray("provides")) mods.put(also.getAsString(), version);
				}
			} catch (IOException | RuntimeException | VersionParsingException e) {
				// See above
			}
		}
		return mods;
	}
}
