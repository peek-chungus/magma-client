package dev.pneumono.test;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.pneumono.client.BackFaces;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.CardSteps;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;

/** Our order for the steps of a frame, see {@link CardSteps}. */
final class Steps {
	/** Something that glows is drawn into a picture of its own first, and that one gets blurred. */
	static final int OUTLINE = 3;

	private Steps() {}

	static boolean here() {
		return !PneumonoClient.BASELINE && !BackFaces.SHADERS && RenderSystem.getDevice().getDeviceInfo().backendName().equals("Vulkan");
	}

	static void on(boolean on) {
		CardSteps.enabled = on;
	}

	static int stops() {
		return CardSteps.stops;
	}

	/** Stops what moves by the clock and not by the ticks of the game. */
	static void still(Minecraft mc, boolean still) {
		mc.options.glintSpeed().set(still ? 0 : 0.5);
		mc.options.panoramaSpeed().set(still ? 0.0 : 1.0);
	}

	static String[] options() {
		return new String[]{"improved-transparency", "old-fog", "no-clouds"};
	}

	static void set(Minecraft mc, String option, boolean on) {
		switch (option) {
			case "improved-transparency" -> mc.options.improvedTransparency().set(on);
			case "old-fog" -> mc.options.improvedFog().set(!on);
			case "no-clouds" -> mc.options.cloudStatus().set(on ? CloudStatus.OFF : CloudStatus.FANCY);
		}
	}
}
