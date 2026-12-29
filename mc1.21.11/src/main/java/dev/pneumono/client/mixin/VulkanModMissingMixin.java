package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.main.SilentInitException;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * VulkanMod asks more of the graphics card and its driver than the game does. A PC that is too old for it got a crash report at every
 * start, which few players understand. This says what to do, the way the game itself does when it can't open its window.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.Vulkan", remap = false)
abstract class VulkanModMissingMixin {
	@WrapMethod(method = "initVulkan", require = 0)
	private static void pneumono$sayWhatToDo(long window, Operation<Void> original) {
		try {
			original.call(window);
		} catch (RuntimeException | LinkageError e) {
			// The message window shows no text with quotes or apostrophes in it.
			String help = """
					This PC could not start Vulkan, which draws the game in this pack.

					Install the newest driver for your graphics card and try again (see aka.ms/mcdriver).
					If that does not help, use the 1.21.11-sodium pack. It has the same features and also runs on older PCs.""";
			LoggerFactory.getLogger("pneumono").error(help);
			TinyFileDialogs.tinyfd_messageBox("Minecraft", help, "ok", "error", true);
			throw new SilentInitException("VulkanMod can't run on this PC", e);
		}
	}
}
