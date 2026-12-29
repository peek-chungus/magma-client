package dev.pneumono.client;

import dev.pneumono.core.Module;
import dev.pneumono.core.Setting;
import dev.pneumono.core.Theme;

/** The title screen, and the theme that every client menu uses even when the title screen is off. */
public final class Look extends Module {
	public final Setting.Choice<Theme> theme = add(new Setting.Choice<>("theme", "Theme for every client menu", Theme.OBSIDIAN));
	public final Setting.Bool moving = add(new Setting.Bool("moving", "Moving background", true));

	Look() {
		super("title_screen", "Title screen and theme", "A volcano title screen, and the colors of the client's menus", Category.VISUAL, true);
		Theme.follow(theme::get);
	}
}
