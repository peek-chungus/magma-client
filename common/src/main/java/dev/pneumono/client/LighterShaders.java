package dev.pneumono.client;

import dev.pneumono.core.FilterShader;

import java.util.concurrent.atomic.AtomicInteger;

/** Changes the shaders for blocks while the game or a mod loads them, so that the graphics card does less for the same picture. */
public final class LighterShaders {
	/** How many were changed, for the tests. */
	public static final AtomicInteger CHANGED = new AtomicInteger();
	/** Decided with the first shader, which comes after our settings. VulkanMod loads its own only once, so switching the feature counts from the next start for all of them. */
	public static Boolean on;

	private LighterShaders() {}

	public static String lighter(String shader) {
		if (on == null) on = !PneumonoClient.BASELINE && Modules.FAST_DRAWING.on();
		if (shader == null || !on) return shader;
		String lighter = FilterShader.lighter(shader);
		if (!lighter.equals(shader)) CHANGED.incrementAndGet();
		return lighter;
	}
}
