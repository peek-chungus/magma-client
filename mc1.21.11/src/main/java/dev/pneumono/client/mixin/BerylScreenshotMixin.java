package dev.pneumono.client.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fixes a crash in Beryl 0.2.1. It takes screenshots from the window's current picture, which is empty until it was shown once after
 * the window changed size, and gone while the window is minimized. Minecraft takes a screenshot by itself for the icon of a new world.
 * In these moments there is none now, and Minecraft tries the icon again a second later.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.util.ScreenshotUtil", remap = false, priority = 1100) // Beryl replaces the method, so come after it.
abstract class BerylScreenshotMixin {
	@Inject(method = "takeScreenshot", at = @At("HEAD"), cancellable = true, require = 0)
	private static void pneumono$needsPicture(CallbackInfo info) {
		if (!FabricLoader.getInstance().isModLoaded("beryl")) return;
		try {
			Object window = pneumono$ask(Class.forName("net.vulkanmod.vulkan.Renderer").getMethod("getInstance").invoke(null), "getSwapChain");
			if (!(boolean) pneumono$ask(window, "hasImages") || (int) pneumono$ask(pneumono$ask(window, "getColorAttachment"), "getCurrentLayout") == 0) info.cancel();
		} catch (ReflectiveOperationException e) {
			// Another version, which may not have this bug.
		}
	}

	@Unique
	private static Object pneumono$ask(Object of, String question) throws ReflectiveOperationException {
		return of.getClass().getMethod(question).invoke(of);
	}
}
