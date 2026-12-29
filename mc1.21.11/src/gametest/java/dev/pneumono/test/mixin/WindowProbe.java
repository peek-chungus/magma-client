package dev.pneumono.test.mixin;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Window.class)
public interface WindowProbe {
	@Invoker("onFramebufferResize")
	void pneumono$onFramebufferResize(long window, int width, int height);
}
