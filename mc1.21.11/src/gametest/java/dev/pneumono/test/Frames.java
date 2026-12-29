package dev.pneumono.test;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import java.util.function.Consumer;

/** Draws frames without waiting for the game's own. Done differently in each Minecraft version. */
public final class Frames {
	/** Whether the world has not been drawn in this frame yet. Only counted next to VulkanMod. */
	public static boolean isNew;

	private Frames() {}

	static void draw(Minecraft minecraft) {
		minecraft.gameRenderer.render(minecraft.getDeltaTracker(), true);
	}

	/** What was drawn last. It arrives a few frames later. */
	static void picture(Minecraft minecraft, Consumer<NativeImage> use) {
		Screenshot.takeScreenshot(minecraft.getMainRenderTarget(), use);
	}
}
