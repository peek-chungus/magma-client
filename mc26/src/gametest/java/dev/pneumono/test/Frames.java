package dev.pneumono.test;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import java.util.function.Consumer;

/** Draws frames without waiting for the game's own. Done differently in each Minecraft version. */
final class Frames {
	private Frames() {}

	static void draw(Minecraft minecraft) {
		DeltaTracker time = minecraft.getDeltaTracker();
		minecraft.gameRenderer.update(time);
		minecraft.gameRenderer.extract(time, true);
		minecraft.gameRenderer.render();
		RenderSystem.getDevice().createCommandEncoder().submit();
	}

	/** What was drawn last. It arrives a few frames later. */
	static void picture(Minecraft minecraft, Consumer<NativeImage> use) {
		Screenshot.takeScreenshot(minecraft.gameRenderer.mainRenderTarget(), use);
	}
}
