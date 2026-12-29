package dev.pneumono.client.vulkan;

import dev.pneumono.client.InputDelay;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.core.Watcher;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkDeviceCreateInfo;
import org.lwjgl.vulkan.VkExtensionProperties;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDevicePresentIdFeaturesKHR;
import org.lwjgl.vulkan.VkPhysicalDevicePresentWaitFeaturesKHR;
import org.lwjgl.vulkan.VkPresentInfoKHR;

import java.nio.IntBuffer;
import java.util.function.IntSupplier;

/** Asks the graphics card when it finished VulkanMod's pictures, and when they got on the screen. Not every driver can tell. */
public final class VulkanScreen implements InputDelay.Screen {
	private static final long TIMEOUT = 100_000_000;

	private static boolean tells;
	private static VulkanScreen current;
	private static VkDevice device;
	private static long swapchain;
	/** The last picture that the graphics card got, and what tells that it is done. 0 if that is known already. */
	private static long lastFence;
	private static long lastPicture;

	private static final Watcher DONE = new Watcher("pneumono watches the card", (id, fence) -> VK10.vkWaitForFences(device, fence, true, TIMEOUT) == VK10.VK_SUCCESS, InputDelay::done);

	private VulkanScreen() {}

	/**
	 * Turns on what tells when a picture is on the screen, if the graphics card has that. Also with the feature off, because the player may
	 * turn it on later, and this is the only time when the game can ask for it. As long as it is off, nothing uses this.
	 */
	public static int createDevice(VkPhysicalDevice card, VkDeviceCreateInfo wanted, IntSupplier create) {
		tells = !PneumonoClient.BASELINE && has(card);
		if (!tells) return create.getAsInt();
		PointerBuffer old = wanted.ppEnabledExtensionNames();
		int count = old == null ? 0 : old.remaining();
		// Never freed, because LWJGL reads the list again after this
		PointerBuffer more = MemoryUtil.memAllocPointer(count + 2);
		for (int i = 0; i < count; i++) more.put(old.get(old.position() + i));
		more.put(MemoryUtil.memASCII(ShownPictures.NUMBERS)).put(MemoryUtil.memASCII(ShownPictures.WAITING)).flip();
		wanted.ppEnabledExtensionNames(more);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			var wait = VkPhysicalDevicePresentWaitFeaturesKHR.calloc(stack).sType$Default().presentWait(true).pNext(wanted.pNext());
			var id = VkPhysicalDevicePresentIdFeaturesKHR.calloc(stack).sType$Default().presentId(true).pNext(wait.address());
			long before = wanted.pNext();
			wanted.pNext(id.address());
			int result = create.getAsInt();
			wanted.pNext(before);
			if (result == VK10.VK_SUCCESS) return result;
		}
		// The driver has it, but not for this. The game must start anyway
		tells = false;
		wanted.ppEnabledExtensionNames(old);
		return create.getAsInt();
	}

	private static boolean has(VkPhysicalDevice card) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer count = stack.mallocInt(1);
			VK10.vkEnumerateDeviceExtensionProperties(card, (String) null, count, null);
			try (VkExtensionProperties.Buffer extensions = VkExtensionProperties.malloc(count.get(0))) {
				VK10.vkEnumerateDeviceExtensionProperties(card, (String) null, count, extensions);
				boolean id = false, wait = false;
				for (VkExtensionProperties extension : extensions) {
					String name = extension.extensionNameString();
					id |= name.equals(ShownPictures.NUMBERS);
					wait |= name.equals(ShownPictures.WAITING);
				}
				return id && wait;
			}
		}
	}

	/** A thread that waits for something may wake up late. The game's own is awake now, so it looks too. */
	@Override
	public void look() {
		if (lastFence == 0 || VK10.vkGetFenceStatus(device, lastFence) != VK10.VK_SUCCESS) return;
		lastFence = 0;
		InputDelay.done(lastPicture, System.nanoTime());
	}

	/** The window's pictures are about to be thrown away. */
	public static void stop() {
		if (current == null) return;
		InputDelay.screen(null);
		DONE.clear();
		ShownPictures.stop();
		current = null;
		swapchain = lastFence = 0;
	}

	/** The fence is about to be used for something else. */
	public static void reuse(long fence) {
		if (fence == lastFence) lastFence = 0;
		DONE.release(fence);
	}

	public static void sent(VkDevice device, long fence) {
		if (current == null || !InputDelay.asks(current)) return;
		VulkanScreen.device = device;
		lastFence = fence;
		lastPicture = InputDelay.picture();
		DONE.watch(lastPicture, fence);
	}

	/** The picture is about to be handed over. */
	public static void beforeShow(VkDevice device, VkPresentInfoKHR present) {
		if (!tells) return;
		long chain = present.pSwapchains().get(0);
		if (chain != swapchain) {
			swapchain = chain;
			VulkanScreen.device = device;
			current = new VulkanScreen();
			InputDelay.screen(current);
		}
		if (InputDelay.asks(current)) ShownPictures.number(present);
	}

	public static void handedOver(int result) {
		if (result == VK10.VK_SUCCESS && current != null && InputDelay.asks(current)) ShownPictures.watch(device, swapchain);
	}
}
