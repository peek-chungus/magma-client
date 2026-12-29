package dev.pneumono.client.mixin;

import com.mojang.renderpearl.api.device.GpuSurface;
import com.mojang.renderpearl.backend.vulkan.D3D12GpuSurface;
import com.mojang.renderpearl.util.dx.dxgi.DXGISwapchain3;
import dev.pneumono.client.platform.Direct3DScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** How the game shows pictures on Windows with its setting "Prefer DXGI Present". */
@Mixin(D3D12GpuSurface.class)
abstract class D3D12GpuSurfaceMixin {
	@Shadow private DXGISwapchain3 swapchain;
	@Shadow private int swapchainWidth;

	@Inject(method = "configure", at = @At("HEAD"))
	private void pneumono$makeAgain(GpuSurface.Configuration config, CallbackInfo info) {
		Direct3DScreen.vsync(config.presentMode() == GpuSurface.PresentMode.FIFO);
		// The game only makes a new line of pictures for a new size
		if (Direct3DScreen.outdated()) swapchainWidth = -1;
	}

	@ModifyArg(method = "configure", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/util/dx/dxgi/DXGISwapchainDesc1;flags(I)V"))
	private int pneumono$flags(int flags) {
		return Direct3DScreen.flags(flags);
	}

	@Inject(method = "configure", at = @At("RETURN"))
	private void pneumono$made(GpuSurface.Configuration config, CallbackInfo info) {
		Direct3DScreen.made(swapchain);
	}

	@Inject(method = "present", at = @At("HEAD"))
	private void pneumono$beforeShow(CallbackInfo info) {
		Direct3DScreen.beforeShow();
	}

	@Inject(method = "present", at = @At("RETURN"))
	private void pneumono$handedOver(CallbackInfo info) {
		Direct3DScreen.handedOver();
	}

	@Inject(method = "destroySwapchain", at = @At("HEAD"))
	private void pneumono$gone(CallbackInfo info) {
		Direct3DScreen.gone();
	}
}
