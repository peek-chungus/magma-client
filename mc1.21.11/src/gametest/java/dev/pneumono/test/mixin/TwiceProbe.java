package dev.pneumono.test.mixin;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.pneumono.test.Work;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.ByteBuffer;

/** Counts the bytes that the game itself copies to the graphics memory. VulkanMod copies them again in its own way. */
@Mixin(VertexFormat.class)
abstract class TwiceProbe {
	@Inject(method = "uploadImmediateVertexBuffer", at = @At("HEAD"))
	private void pneumono$count(ByteBuffer data, CallbackInfoReturnable<GpuBuffer> info) {
		Work.copied += data.remaining();
	}
}
