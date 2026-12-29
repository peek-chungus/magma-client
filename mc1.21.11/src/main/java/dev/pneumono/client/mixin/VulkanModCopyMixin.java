package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.pneumono.client.Modules;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/**
 * VulkanMod 0.6.8 copies everything it draws this way to the graphics memory twice: first as the game does, and then again in its own
 * drawer. Nothing ever reads the first copy, so an old one will do. VulkanMod replaces the whole method, so this has to come after it.
 */
@Mixin(value = RenderType.class, priority = 1100)
abstract class VulkanModCopyMixin {
	/** Where the last first copy went. */
	@Unique private static GpuBuffer pneumono$first;
	/** Set by the second copy, because without it the first one is needed. */
	@Unique private static boolean pneumono$twice;

	@WrapOperation(method = "draw", at = {
			@At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexFormat;uploadImmediateVertexBuffer(Ljava/nio/ByteBuffer;)Lcom/mojang/blaze3d/buffers/GpuBuffer;"),
			@At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexFormat;uploadImmediateIndexBuffer(Ljava/nio/ByteBuffer;)Lcom/mojang/blaze3d/buffers/GpuBuffer;")}, require = 0)
	private GpuBuffer pneumono$once(VertexFormat format, ByteBuffer data, Operation<GpuBuffer> copy) {
		if (!pneumono$twice || !Modules.FAST_DRAWING.on()) pneumono$first = copy.call(format, data);
		return pneumono$first;
	}

	@Inject(method = "draw", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/Drawer;draw(Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Lcom/mojang/blaze3d/vertex/VertexFormat$Mode;Lcom/mojang/blaze3d/vertex/VertexFormat;I)V"), require = 0)
	private void pneumono$again(MeshData mesh, CallbackInfo info) {
		pneumono$twice = true;
	}
}
