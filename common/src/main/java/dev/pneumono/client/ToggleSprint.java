package dev.pneumono.client;

import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;

/** Makes the sprint and sneak keys work the way the game's own "Toggle" control options do. */
public final class ToggleSprint extends Module {
	public final Setting.Bool sprint = add(new Setting.Bool("sprint", "Toggle sprint", true));
	public final Setting.Bool sneak = add(new Setting.Bool("sneak", "Toggle sneak", false));
	public final Setting.Bool status = add(new Setting.Bool("status", "Show on screen when it is on", true));

	ToggleSprint() {
		super("sprint_toggle", "Sprint toggle", "The sprint key stays on until you press it again, like the game's own toggle option. Can do the same for sneaking", Category.GAMEPLAY, false);
	}

	/** Whether the key with this name should stay down until it is pressed again. */
	public boolean toggles(String key) {
		return on() && switch (key) {
			case "key.sprint" -> sprint.get();
			case "key.sneak" -> sneak.get();
			default -> false;
		};
	}
}
