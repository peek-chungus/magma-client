package dev.pneumono.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Some servers send a resource pack with its own shaders for items and mobs, for example to show shapes that the game doesn't have.
 * Such a shader may move the corners it gets or make holes, so then nobody can know what you see. Render thread only.
 */
public final class PackShaders {
	private static boolean known, replaced;

	private PackShaders() {}

	/** For every time the game loads its shaders. */
	public static void forget() {
		known = false;
	}

	/** Whether a resource pack draws items or mobs in its own way. */
	public static boolean replaced() {
		if (!known) {
			known = true;
			replaced = Minecraft.getInstance().getResourceManager().listResources("shaders", PackShaders::matters).values().stream()
					.anyMatch(shader -> !shader.sourcePackId().equals("vanilla"));
		}
		return replaced;
	}

	private static boolean matters(Identifier shader) {
		if (!shader.getNamespace().equals("minecraft")) return false;
		String path = shader.getPath();
		return path.startsWith("shaders/core/entity.") || path.startsWith("shaders/core/item.") || path.startsWith("shaders/core/rendertype_item_entity")
				|| path.startsWith("shaders/include/");
	}
}
