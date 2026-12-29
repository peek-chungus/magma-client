package dev.pneumono.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/** The menu starts out on Right Shift and the zoom on C. Many players sneak with one of these, often with settings from an older Minecraft. */
public final class OwnKeys {
	private OwnKeys() {}

	/** What the player put on the key that this one of the client starts out on, or null. That goes first until the player picks another key here. */
	public static KeyMapping takenBy(KeyMapping ours) {
		if (!ours.isDefault()) return null;
		for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
			if (other != ours && !other.isDefault() && ours.same(other)) return other;
		}
		return null;
	}

	/** Like: C is already "Sneak" */
	public static String taken(KeyMapping ours, KeyMapping other) {
		return ours.getTranslatedKeyMessage().getString() + " is already \"" + I18n.get(other.getName()) + "\"";
	}
}
