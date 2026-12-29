package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.Window;
import dev.pneumono.client.platform.NewestMouse;
import org.spongepowered.asm.mixin.Mixin;

/** The game throws its pictures away for a new window size, so that has to wait while one is being drawn. */
@Mixin(Window.class)
abstract class WindowSizeMixin {
	@WrapMethod(method = "onFramebufferResize")
	private void pneumono$pictureSize(long window, int width, int height, Operation<Void> resize) {
		NewestMouse.handle(() -> resize.call(window, width, height));
	}

	@WrapMethod(method = "onResize")
	private void pneumono$windowSize(long window, int width, int height, Operation<Void> resize) {
		NewestMouse.handle(() -> resize.call(window, width, height));
	}
}
