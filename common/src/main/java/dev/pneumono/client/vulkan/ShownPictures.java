package dev.pneumono.client.vulkan;

import dev.pneumono.client.InputDelay;
import dev.pneumono.core.Watcher;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.KHRPresentId;
import org.lwjgl.vulkan.KHRPresentWait;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPresentIdKHR;
import org.lwjgl.vulkan.VkPresentInfoKHR;

/** Asks a Vulkan driver when pictures got on the screen. Not every driver can tell, and it needs a number for each picture. */
public final class ShownPictures {
	/** What the driver has to have for this. */
	public static final String NUMBERS = KHRPresentId.VK_KHR_PRESENT_ID_EXTENSION_NAME, WAITING = KHRPresentWait.VK_KHR_PRESENT_WAIT_EXTENSION_NAME;
	private static final long TIMEOUT = 100_000_000;

	private static VkDevice device;
	/** Tells the driver the number of a picture. One for all of them, because nothing should be allocated per frame. */
	private static VkPresentIdKHR number;
	private static long numberValue;

	private static final Watcher SHOWN = new Watcher("pneumono watches the screen", (picture, line) -> KHRPresentWait.vkWaitForPresentKHR(device, line, picture, TIMEOUT) == VK10.VK_SUCCESS, InputDelay::shown);

	private ShownPictures() {}

	/** The picture that the game works on is about to be handed over. */
	public static void number(VkPresentInfoKHR present) {
		if (number == null) {
			numberValue = MemoryUtil.nmemAlloc(8);
			number = VkPresentIdKHR.calloc().sType$Default().swapchainCount(1).pPresentIds(MemoryUtil.memLongBuffer(numberValue, 1));
		}
		MemoryUtil.memPutLong(numberValue, InputDelay.picture());
		number.pNext(present.pNext());
		VkPresentInfoKHR.npNext(present.address(), number.address());
	}

	/** It was handed over with its number. */
	public static void watch(VkDevice device, long line) {
		ShownPictures.device = device;
		SHOWN.watch(InputDelay.picture(), line);
	}

	/** Has to come before the window's pictures are thrown away. Returns once the driver isn't asked about them any more. */
	public static void stop() {
		SHOWN.clear();
	}
}
