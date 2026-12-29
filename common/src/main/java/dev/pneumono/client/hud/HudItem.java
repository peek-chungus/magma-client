package dev.pneumono.client.hud;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.core.HudModule;
import dev.pneumono.core.HudPosition.Anchor;

/** A HUD box. Sizes are in unscaled GUI pixels. */
public abstract class HudItem extends HudModule {
	protected static final int TEXT = 0xFFFFFFFF;
	protected static final int BACK = 0x80000000;

	protected HudItem(String id, String name, String description, boolean on, Anchor h, Anchor v, int dx, int dy) {
		super(id, name, description, on, h, v, dx, dy);
	}

	protected HudItem(String id, String name, String description, boolean on, Anchor h, Anchor v, int dx, int dy, boolean background) {
		super(id, name, description, on, h, v, dx, dy, background);
	}

	/** Refreshes what the box shows. In the editor, boxes with nothing to show use sample content. */
	public abstract void prepare(boolean editing);

	/** Whether the box can have something to show in this world. One that can't leaves its place to the others. */
	public boolean possible() {
		return true;
	}

	/** Zero hides the box. */
	public abstract int width();

	public abstract int height();

	/** The most this box usually takes up. Its place depends on that, so that nothing jumps while its content changes. */
	public int fullWidth() {
		return width();
	}

	public int fullHeight() {
		return height();
	}

	/**
	 * Says how wide the box may get where it is now, and whether its lower edge stays when it shows more. What comes and goes
	 * then belongs at the top, so that the rest does not move. Most boxes need neither.
	 */
	public void placed(int room, boolean growsUp) {}

	public abstract void draw(Draw draw);
}
