package dev.pneumono.test;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Draws frames without waiting for the game's own. Done differently in each Minecraft version. */
final class Frames {
	private Frames() {}

	static void draw(Minecraft minecraft) {
		minecraft.gameRenderer.render(minecraft.getDeltaTracker(), true);
	}

	/** What was drawn last. It arrives a few frames later. */
	static void picture(Minecraft minecraft, Consumer<NativeImage> use) {
		Screenshot.takeScreenshot(minecraft.getMainRenderTarget(), use);
	}

	/** Adds a picture to the HUD for good. It is only there while the supplier names one. */
	static void onHud(Identifier id, Supplier<Identifier> picture) {
		HudElementRegistry.addLast(id, (graphics, delta) -> {
			if (picture.get() != null) graphics.blit(RenderPipelines.GUI_TEXTURED, picture.get(), 40, 40, 0, 0, 32, 32, 32, 32);
		});
	}

	/** Makes a new empty picture. If there is one with this name already, it is gone. */
	static void makePicture(Minecraft minecraft, Identifier name) {
		minecraft.getTextureManager().register(name, new DynamicTexture(() -> "a picture", new NativeImage(32, 32, true)));
	}

	static void removePicture(Minecraft minecraft, Identifier name) {
		minecraft.getTextureManager().release(name);
	}
}
