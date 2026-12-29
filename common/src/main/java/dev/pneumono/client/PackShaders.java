package dev.pneumono.client;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.util.Map;
import java.util.function.Predicate;

/**
 * Some servers send a resource pack with its own shaders for items and mobs, for example to show shapes that the game doesn't have.
 * Such a shader may move the corners it gets or make holes, so then nobody can know what you see.
 */
public final class PackShaders {
	private static volatile boolean found, replaced, foundOnScreen, replacedOnScreen;

	private PackShaders() {}

	/** The game has looked for shaders, but doesn't draw with them yet. */
	public static void found(Map<Identifier, Resource> shaders) {
		found = inPacks(shaders, path -> path.startsWith("shaders/core/entity.") || path.startsWith("shaders/core/item.") || path.startsWith("shaders/core/rendertype_item_entity"));
		foundOnScreen = inPacks(shaders, path -> path.startsWith("shaders/core/position_tex_color."));
	}

	/** From now on, the game draws with the shaders that it found last. */
	public static void loaded() {
		replaced = found;
		replacedOnScreen = foundOnScreen;
	}

	/** Whether a resource pack draws items or mobs in its own way. */
	public static boolean replaced() {
		return replaced;
	}

	/** Whether a resource pack draws pictures on the screen in its own way, for example parts of the HUD. */
	public static boolean replacedOnScreen() {
		return replacedOnScreen;
	}

	private static boolean inPacks(Map<Identifier, Resource> shaders, Predicate<String> matters) {
		return shaders.entrySet().stream().anyMatch(shader -> {
			String path = shader.getKey().getPath();
			return shader.getKey().getNamespace().equals("minecraft") && (path.startsWith("shaders/include/") || matters.test(path)) && !shader.getValue().sourcePackId().equals("vanilla");
		});
	}
}
