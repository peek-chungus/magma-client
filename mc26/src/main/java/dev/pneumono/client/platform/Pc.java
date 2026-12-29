package dev.pneumono.client.platform;

import com.mojang.blaze3d.platform.Monitor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.DeviceInfo;
import dev.pneumono.core.tune.Hardware.GpuType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.components.debug.DebugEntrySystemSpecs;

/** What the game knows about the graphics card and screen, for auto-tune. */
public final class Pc {
	private Pc() {}

	private static DeviceInfo device() {
		return RenderSystem.getDevice().getDeviceInfo();
	}

	public static String gpuName() {
		return device().name();
	}

	public static GpuType gpuType() {
		return switch (device().type()) {
			case INTEGRATED -> GpuType.INTEGRATED;
			case DISCRETE -> GpuType.DISCRETE;
			case CPU -> GpuType.SOFTWARE;
			case VIRTUAL, OTHER -> GpuType.UNKNOWN;
		};
	}

	public static String graphicsApi() {
		return device().backendName();
	}

	/** Asks the system the first time, which takes a while. */
	public static String cpuName() {
		return DebugEntrySystemSpecs.getCpuInfo();
	}

	/** Pixels on the screen the game is on, or 0 when unknown. */
	public static int screenPixels() {
		Monitor monitor = Minecraft.getInstance().getWindow().findBestMonitor();
		return monitor == null ? 0 : monitor.currentMode().getWidth() * monitor.currentMode().getHeight();
	}

	/** Null in versions without this setting. */
	public static OptionInstance<Boolean> improvedFog() {
		return Minecraft.getInstance().options.improvedFog();
	}
}
