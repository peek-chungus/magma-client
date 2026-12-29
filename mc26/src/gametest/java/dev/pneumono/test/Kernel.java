package dev.pneumono.test;

/** Only 1.21.11 with VulkanMod can work out corners on the graphics card. */
final class Kernel {
	private Kernel() {}

	static boolean possible() {
		return false;
	}

	static boolean ready() {
		return false;
	}

	static void always(Boolean always) {}

	static int drawn() {
		return 0;
	}

	static long checked() {
		return 0;
	}
}
