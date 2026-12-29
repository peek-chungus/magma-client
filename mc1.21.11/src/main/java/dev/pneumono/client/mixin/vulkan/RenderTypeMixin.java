package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.pneumono.client.vulkan.CornerKernel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.vulkanmod.vulkan.Drawer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/** Draws with corners that the graphics card works out, see {@link CornerKernel}. VulkanMod replaces the whole method, so this has to come after it. */
@Mixin(value = RenderType.class, priority = 1100)
abstract class RenderTypeMixin {
	@Inject(method = "draw", at = @At("HEAD"))
	private void pneumono$start(MeshData mesh, CallbackInfo info) {
		CornerKernel.start(mesh);
	}

	@WrapWithCondition(method = "draw", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/Drawer;draw(Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Lcom/mojang/blaze3d/vertex/VertexFormat$Mode;Lcom/mojang/blaze3d/vertex/VertexFormat;I)V"))
	private boolean pneumono$draw(Drawer drawer, ByteBuffer corners, ByteBuffer order, VertexFormat.Mode mode, VertexFormat format, int count) {
		return !CornerKernel.draw(drawer, mode);
	}
}
