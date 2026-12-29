package dev.pneumono.client.mixin;

import com.mojang.renderpearl.backend.vulkan.D3D12GpuSurface;
import dev.pneumono.client.platform.FrameQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** How the game shows frames on Windows. */
@Mixin(D3D12GpuSurface.class)
abstract class D3D12GpuSurfaceMixin {
	@ModifyArg(method = "configure", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/util/dx/dxgi/DXGISwapchain3;setMaximumLatency(I)I"))
	private int pneumono$queue(int frames) {
		return FrameQueue.windowsFrames(frames);
	}
}
