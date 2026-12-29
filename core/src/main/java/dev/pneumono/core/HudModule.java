package dev.pneumono.core;

/** A module that draws a box on screen. Position is stored relative to an anchor so it survives window resizes. */
public class HudModule extends Module {
	public final HudPosition position;
	public final Setting.Num scale = add(new Setting.Num("scale", "Scale", 1.0, 0.5, 3.0, 0.05));
	public final Setting.Bool background;

	public HudModule(String id, String name, String description, boolean on, HudPosition.Anchor h, HudPosition.Anchor v, int dx, int dy) {
		this(id, name, description, on, h, v, dx, dy, true);
	}

	public HudModule(String id, String name, String description, boolean on, HudPosition.Anchor h, HudPosition.Anchor v, int dx, int dy, boolean background) {
		super(id, name, description, Category.HUD, on);
		this.background = add(new Setting.Bool("background", "Background", background));
		this.position = new HudPosition(h, v, dx, dy);
	}
}
