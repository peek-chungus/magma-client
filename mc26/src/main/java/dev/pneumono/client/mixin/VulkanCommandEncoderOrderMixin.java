package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanTransientMemory;
import dev.pneumono.client.platform.CardSteps;
import org.joml.Vector4fc;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.ByteBuffer;

/** This is where the game writes down what the graphics card has to do. {@link CardSteps} decides where in the frame each step goes. */
@Mixin(VulkanCommandEncoder.class)
abstract class VulkanCommandEncoderOrderMixin implements CardSteps.Sorted {
	@Shadow @Final private VulkanDevice device;
	@Unique private CardSteps pneumono$steps;

	@Override
	public CardSteps pneumono$steps() {
		if (pneumono$steps == null) pneumono$steps = new CardSteps((VulkanCommandEncoder) (Object) this);
		return pneumono$steps;
	}

	@Shadow
	public abstract void clearColorTexture(GpuTexture picture, Vector4fc color);

	@Shadow
	public abstract void clearDepthTexture(GpuTexture picture, double depth);

	@WrapMethod(method = "commandBuffer")
	private VkCommandBuffer pneumono$commands(Operation<VkCommandBuffer> original) {
		VkCommandBuffer commands = pneumono$steps().commands();
		return commands == null ? original.call() : commands;
	}

	@WrapMethod(method = "memoryBarrier(Lorg/lwjgl/system/MemoryStack;)V")
	private void pneumono$stop(MemoryStack stack, Operation<Void> stop) {
		if (!pneumono$steps().noStop()) stop.call(stack);
	}

	/** The game calls this before it sends anything to the card. New pictures get ready first, then come our groups. */
	@WrapMethod(method = "endCommandBuffer")
	private void pneumono$end(Operation<Void> end) {
		end.call();
		pneumono$steps().finish();
	}

	@WrapMethod(method = "createRenderPass")
	private RenderPassBackend pneumono$open(RenderPassDescriptor descriptor, Operation<RenderPassBackend> open) {
		return pneumono$steps().ours() ? pneumono$steps.open(descriptor) : open.call(descriptor);
	}

	@WrapMethod(method = "submitRenderPass")
	private void pneumono$close(Operation<Void> close) {
		if (pneumono$steps().drawing()) pneumono$steps.close();
		else close.call();
	}

	@WrapMethod(method = "clearColorTexture")
	private void pneumono$clearColor(GpuTexture picture, Vector4fc color, Operation<Void> clear) {
		if (pneumono$steps().clear(picture, VK12.VK_IMAGE_ASPECT_COLOR_BIT, color, 0, 0)) return;
		clear.call(picture, color);
		pneumono$steps.copied();
	}

	@WrapMethod(method = "clearDepthTexture")
	private void pneumono$clearDepth(GpuTexture picture, double depth, Operation<Void> clear) {
		if (pneumono$steps().clear(picture, VK12.VK_IMAGE_ASPECT_DEPTH_BIT, null, (float) depth, 0)) return;
		clear.call(picture, depth);
		pneumono$steps.copied();
	}

	@WrapMethod(method = "clearStencilTexture")
	private void pneumono$clearStencil(GpuTexture picture, byte stencil, Operation<Void> clear) {
		if (pneumono$steps().clear(picture, VK12.VK_IMAGE_ASPECT_STENCIL_BIT, null, 0, stencil)) return;
		clear.call(picture, stencil);
		pneumono$steps.copied();
	}

	@WrapMethod(method = "clearColorAndDepthTextures")
	private void pneumono$clearBoth(GpuTexture colors, Vector4fc color, GpuTexture depths, double depth, Operation<Void> clear) {
		if (pneumono$steps().ours()) {
			clearColorTexture(colors, color);
			clearDepthTexture(depths, depth);
		} else {
			clear.call(colors, color, depths, depth);
		}
	}

	@WrapMethod(method = "writeToBuffer")
	private void pneumono$fillBuffer(GpuBufferSlice into, ByteBuffer data, Operation<Void> copy) {
		pneumono$steps().intoBuffer(null, into.buffer(), into.offset(), data.remaining());
		copy.call(into, data);
		pneumono$steps.copied();
	}

	@WrapOperation(method = "writeToBuffer", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/vulkan/VulkanTransientMemory;uploadStaging(Ljava/nio/ByteBuffer;JI)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
	private GpuBufferSlice pneumono$readDirectly(VulkanTransientMemory memory, ByteBuffer data, long alignment, int usage, Operation<GpuBufferSlice> put, @Local(argsOnly = true) GpuBufferSlice into) {
		if (!pneumono$steps.direct(into, data.remaining())) return put.call(memory, data, alignment, usage);
		GpuBufferSlice from = put.call(memory, data, (long) device.getDeviceInfo().limits().minUniformOffsetAlignment(), usage | GpuBuffer.USAGE_UNIFORM);
		pneumono$steps.fresh(into.buffer(), from);
		return from;
	}

	@WrapMethod(method = "copyToBuffer")
	private void pneumono$copyBuffer(GpuBufferSlice from, GpuBufferSlice into, Operation<Void> copy) {
		pneumono$steps().intoBuffer(from.buffer(), into.buffer(), into.offset(), from.length());
		copy.call(from, into);
		pneumono$steps.copied();
	}

	@WrapMethod(method = "writeToTexture")
	private void pneumono$fillPicture(GpuTexture into, ByteBuffer data, int level, int layer, int x, int y, int width, int height, Operation<Void> copy) {
		pneumono$steps().intoPicture(null, into, level, layer, x, y, width, height);
		copy.call(into, data, level, layer, x, y, width, height);
		pneumono$steps.copied();
	}

	@WrapMethod(method = "copyBufferToTexture")
	private void pneumono$bufferToPicture(GpuBufferSlice from, int fromX, int fromY, int fromWidth, int fromHeight, GpuTexture into, int x, int y, int width, int height, int level, int layer, Operation<Void> copy) {
		pneumono$steps().intoPicture(from.buffer(), into, level, layer, x, y, width, height);
		copy.call(from, fromX, fromY, fromWidth, fromHeight, into, x, y, width, height, level, layer);
		pneumono$steps.copied();
	}

	@WrapMethod(method = "copyTextureToBuffer")
	private void pneumono$pictureToBuffer(GpuTexture from, GpuBuffer into, long start, int level, int x, int y, int width, int height, Operation<Void> copy) {
		pneumono$steps().outOfPicture(from, into, start, (long) width * height * from.getFormat().blockSize());
		copy.call(from, into, start, level, x, y, width, height);
		pneumono$steps.copied();
	}

	@WrapMethod(method = "copyTextureToTexture")
	private void pneumono$copyPicture(GpuTexture from, GpuTexture into, int level, int x, int y, int fromX, int fromY, int width, int height, Operation<Void> copy) {
		pneumono$steps().betweenPictures(from, into, level, x, y, width, height);
		copy.call(from, into, level, x, y, fromX, fromY, width, height);
		pneumono$steps.copied();
	}
}
