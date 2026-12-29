package dev.pneumono.client;

import dev.pneumono.core.Module;

public final class SmoothMotion extends Module {
	SmoothMotion() {
		super("smooth_motion", "Smooth motion", "Draws movement at the exact time of each frame, and keeps frames evenly spaced under an FPS limit", Category.PERFORMANCE, true);
	}
}
