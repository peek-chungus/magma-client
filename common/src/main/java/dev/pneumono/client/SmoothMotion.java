package dev.pneumono.client;

import dev.pneumono.client.platform.Game;
import dev.pneumono.core.Module;

public final class SmoothMotion extends Module {
	SmoothMotion() {
		super("smooth_motion", "Smooth motion", "Draws movement at the exact time of each frame" + (Game.SPACES_FRAMES ? ", and keeps frames evenly spaced under an FPS limit" : ""), Category.PERFORMANCE, true);
	}
}
