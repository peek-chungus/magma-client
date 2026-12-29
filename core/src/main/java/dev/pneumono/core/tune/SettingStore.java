package dev.pneumono.core.tune;

/** The game's own settings as text. */
public interface SettingStore {
	/** The game's own graphics preset. The game switches it to Custom by itself when one of its settings changes. */
	String PRESET = "graphics_preset";

	/** The current value, or null when this Minecraft version has no such setting. */
	String get(String id);

	/** Whether the setting exists here and this text is a value for it. */
	boolean accepts(String id, String value);

	/** Changes a setting. The game may clamp the value. */
	void set(String id, String value);
}
