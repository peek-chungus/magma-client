package dev.pneumono.client;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.util.Map;

/**
 * Some servers send a resource pack with its own shaders for items and mobs, for example to show shapes that the game doesn't have.
 * Such a shader may move the corners it gets or make holes, so then nobody can know what you see.
 */
public final class PackShaders {
	private static volatile boolean found, replaced;

	private PackShaders() {}

	/** The game has looked for shaders, but doesn't draw with them yet. */
	public static void found(Map<Identifier, Resource> shaders) {
		found = shaders.entrySet().stream().anyMatch(shader -> matters(shader.getKey()) && !shader.getValue().sourcePackId().equals("vanilla"));
	}

	/** From now on, the game draws with the shaders that it found last. */
	public static void loaded() {
		replaced = found;
	}

	/** Whether a resource pack draws items or mobs in its own way. */
	public static boolean replaced() {
		return replaced;
	}

	private static boolean matters(Identifier shader) {
		if (!shader.getNamespace().equals("minecraft")) return false;
		String path = shader.getPath();
		return path.startsWith("shaders/core/entity.") || path.startsWith("shaders/core/item.") || path.startsWith("shaders/core/rendertype_item_entity")
				|| path.startsWith("shaders/include/");
	}
}
