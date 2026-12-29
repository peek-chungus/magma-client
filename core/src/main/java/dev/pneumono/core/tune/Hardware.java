package dev.pneumono.core.tune;

/** What the client found out about this PC. It is only shown on screen and used to pick settings; it is never sent anywhere. */
public record Hardware(String gpu, GpuType type, String graphicsApi, int threads, int ramMb, int gameMemoryMb, int screenPixels) {
	/** What the graphics driver says the card is. OpenGL drivers do not say, so this is often a guess or UNKNOWN. */
	public enum GpuType { INTEGRATED, DISCRETE, SOFTWARE, UNKNOWN }

	/** Zero means unknown for every number. NVIDIA's OpenGL driver adds "/PCIe/SSE2" to the name, which says nothing about the card. */
	public Hardware {
		gpu = gpu == null || gpu.isBlank() ? "Unknown graphics card" : gpu.strip().replaceFirst("(?i)/PCIe(/SSE2)?$", "");
	}
}
