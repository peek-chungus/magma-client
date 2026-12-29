package dev.pneumono.client.platform;

import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import com.mojang.renderpearl.backend.vulkan.init.VulkanPNextStruct;
import dev.pneumono.client.InputDelay;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.vulkan.ShownPictures;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPhysicalDevicePresentIdFeaturesKHR;
import org.lwjgl.vulkan.VkPhysicalDevicePresentWaitFeaturesKHR;
import org.lwjgl.vulkan.VkPresentInfoKHR;

import java.util.HashSet;
import java.util.Set;

/** The line of finished pictures where the game shows them through Vulkan, which is the normal way. Some drivers can tell when one got on the screen. */
public final class VulkanScreen implements InputDelay.Screen {
	private static final FeatureSet TELLS = new FeatureSet("Present wait", Set.of(ShownPictures.NUMBERS, ShownPictures.WAITING), Set.of(
			new VulkanFeature(new VulkanPNextStruct(VkPhysicalDevicePresentIdFeaturesKHR.class), "presentId"),
			new VulkanFeature(new VulkanPNextStruct(VkPhysicalDevicePresentWaitFeaturesKHR.class), "presentWait")));

	private static boolean tells;
	private static VulkanScreen current;
	/** Which of the window's images the next picture ends up on. */
	private static int image;

	private final VkDevice device;
	private final long line;

	private VulkanScreen(VkDevice device, long line) {
		this.device = device;
		this.line = line;
	}

	/**
	 * What the game asks for if the graphics card has it. Also with the feature off, because the player may turn it on later, and this is the
	 * only time when the game can ask. As long as it is off, nothing uses this.
	 */
	public static Set<FeatureSet> optional(Set<FeatureSet> game) {
		if (PneumonoClient.BASELINE) return game;
		Set<FeatureSet> more = new HashSet<>(game);
		more.add(TELLS);
		return more;
	}

	/** The same without this, or null if the graphics card doesn't have it. */
	public static FeatureSet without(FeatureSet wanted) {
		if (!wanted.contains(TELLS)) return null;
		Set<String> extensions = new HashSet<>(wanted.extensions());
		extensions.removeAll(TELLS.extensions());
		Set<VulkanFeature> features = new HashSet<>(wanted.features());
		features.removeAll(TELLS.features());
		return new FeatureSet(wanted.name(), extensions, features, wanted.condition());
	}

	/** The driver turned it on. */
	public static void canTell() {
		tells = true;
	}

	/** The window has a new line of pictures. */
	public static void made(VkDevice device, long line) {
		if (!tells) return;
		current = new VulkanScreen(device, line);
		Card.watchFor(current);
	}

	/** The game is about to throw its line of pictures away. */
	public static void gone() {
		if (current == null) return;
		Card.stop();
		ShownPictures.stop();
		current = null;
	}

	public static void image(int next) {
		image = next;
	}

	/** For {@link InputDelay#sent}. The card can't finish a picture before the image for it has left the screen. Direct3D has no such images. */
	public static int image() {
		return current == null ? (int) InputDelay.picture() : image;
	}

	/** The picture is about to be handed over. */
	public static void beforeShow(VkPresentInfoKHR present) {
		if (current != null && InputDelay.asks(current)) ShownPictures.number(present);
	}

	public static void handedOver(int result) {
		if (result == VK12.VK_SUCCESS && current != null && InputDelay.asks(current)) ShownPictures.watch(current.device, current.line);
	}

	@Override
	public void look() {
		Card.look();
	}
}
