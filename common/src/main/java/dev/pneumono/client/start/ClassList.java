package dev.pneumono.client.start;

import net.fabricmc.loader.api.FabricLoader;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Reads the lists made by tools/start_classes.py and tools/PlayClasses.java. */
public final class ClassList {
	private ClassList() {}

	public static List<String> read(String file) throws IOException {
		try (InputStream in = ClassList.class.getResourceAsStream("/pneumono/" + file)) {
			if (in == null) throw new FileNotFoundException(file);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
		}
	}

	/** The lists have the names of the packaged game. While developing, 1.21.11 runs with readable ones. */
	public static String name(String listed) {
		FabricLoader loader = FabricLoader.getInstance();
		if (!loader.isDevelopmentEnvironment() || !loader.getMappingResolver().getNamespaces().contains("intermediary")) return listed;
		return loader.getMappingResolver().mapClassName("intermediary", listed);
	}
}
