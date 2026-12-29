package bench;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;

/** The calls that differ between Minecraft versions. */
final class Game {
	private Game() {}

	static Screen screen(Minecraft minecraft) {
		return minecraft.gui.screen();
	}

	static void setScreen(Minecraft minecraft, Screen screen) {
		minecraft.gui.setScreen(screen);
	}

	static boolean hasOverlay(Minecraft minecraft) {
		return minecraft.gui.overlay() != null;
	}

	static String graphics() {
		return RenderSystem.getDevice().getDeviceInfo().backendName() + ", " + RenderSystem.getDevice().getDeviceInfo().name();
	}

	static void screenshot(Minecraft minecraft) {
		Screenshot.grab(minecraft.gameDirectory, minecraft.gameRenderer.mainRenderTarget(), message -> {});
	}
}
