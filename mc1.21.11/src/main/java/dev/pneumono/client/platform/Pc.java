package dev.pneumono.client.platform;

import com.mojang.blaze3d.platform.GLX;
import com.mojang.blaze3d.platform.Monitor;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.pneumono.core.tune.Hardware.GpuType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;

/** What the game knows about the graphics card and screen, for auto-tune. */
public final class Pc {
	private Pc() {}

	/** VulkanMod answers this too, with the name Vulkan gives. */
	public static String gpuName() {
		return RenderSystem.getDevice().getRenderer();
	}

	/** This version does not say, so the name has to do. */
	public static GpuType gpuType() {
		return GpuType.UNKNOWN;
	}

	public static String graphicsApi() {
		return RenderSystem.getDevice().getBackendName();
	}

	/** Asks the system the first time, which takes a while. */
	public static String cpuName() {
		return GLX._getCpuInfo();
	}

	/** Pixels on the screen the game is on, or 0 when unknown. */
	public static int screenPixels() {
		Monitor monitor = Minecraft.getInstance().getWindow().findBestMonitor();
		return monitor == null ? 0 : monitor.getCurrentMode().getWidth() * monitor.getCurrentMode().getHeight();
	}

	/** Null in versions without this setting. */
	public static OptionInstance<Boolean> improvedFog() {
		return null;
	}
}
