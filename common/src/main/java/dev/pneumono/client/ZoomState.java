package dev.pneumono.client;

import dev.pneumono.core.Smooth;
import dev.pneumono.client.platform.Game;
import net.minecraft.client.KeyMapping;

public final class ZoomState {
	private static final Smooth SMOOTH = new Smooth(1);
	private static final double MAX = 50;
	private static double scrolled = 1;
	private static float lastFov;

	private ZoomState() {}

	public static boolean held() {
		return Modules.ZOOM.on() && PneumonoClient.ZOOM_KEY.isDown() && Game.screen() == null;
	}

	/** Whether the player is zooming with the key that this other action is on as well. */
	public static boolean uses(KeyMapping other) {
		return held() && PneumonoClient.ZOOM_KEY.same(other);
	}

	/** Called once per frame by the camera. */
	public static float apply(float fov) {
		boolean held = held();
		if (!held) scrolled = 1;
		double target = held ? Math.clamp(Modules.ZOOM.factor.get() * scrolled, 1.0, MAX) : 1;
		lastFov = (float) (fov / SMOOTH.update(target, Modules.ZOOM.smooth.get(), System.nanoTime()));
		return lastFov;
	}

	public static float lastFov() {
		return lastFov;
	}

	public static boolean scroll(double amount) {
		if (!held() || !Modules.ZOOM.scroll.get() || amount == 0) return false;
		// Stops where the zoom stops, so that scrolling back works right away.
		double factor = Modules.ZOOM.factor.get();
		scrolled = Math.clamp(scrolled * (amount > 0 ? 1.15 : 1 / 1.15), 1 / factor, MAX / factor);
		return true;
	}

	/** Slows the mouse to match the zoom. */
	public static double turnScale() {
		return 1 / SMOOTH.value();
	}
}
