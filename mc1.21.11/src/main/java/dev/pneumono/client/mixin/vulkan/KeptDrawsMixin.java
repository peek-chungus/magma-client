package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.vulkan.KeptDraws;
import dev.pneumono.client.vulkan.LandPlaces;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.build.UploadBuffer;
import net.vulkanmod.render.chunk.buffer.DrawBuffers;
import net.vulkanmod.render.chunk.util.StaticQueue;
import net.vulkanmod.render.vertex.TerrainRenderType;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.memory.MemoryType;
import net.vulkanmod.vulkan.memory.buffer.Buffer;
import net.vulkanmod.vulkan.memory.buffer.BufferSlice;
import net.vulkanmod.vulkan.memory.buffer.IndirectBuffer;
import net.vulkanmod.vulkan.memory.buffer.UniformBuffer;
import org.joml.Vector3d;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/** Writes down what to draw of a piece of land only when it changed, see {@link KeptDraws}. All pieces share one buffer, see {@link LandPlaces}. */
@Mixin(value = DrawBuffers.class, remap = false)
abstract class KeptDrawsMixin implements KeptDraws.Land {
	@Shadow @Final private static long cmdBufferPtr;
	@Shadow @Final private UniformBuffer sectionDataBuffer;
	/** One for each kind of block. */
	@Unique private final KeptDraws[] pneumono$kept = new KeptDraws[TerrainRenderType.VALUES.length];
	@Unique private int pneumono$changes;

	@Override
	public void pneumono$changed() {
		pneumono$changes++;
	}

	@Inject(method = "upload", at = @At("HEAD"))
	private void pneumono$newFaces(RenderSection section, UploadBuffer faces, TerrainRenderType kind, CallbackInfo info) {
		pneumono$changes++;
	}

	@Inject(method = "buildDrawBatchesIndirect", at = @At("HEAD"), cancellable = true)
	private void pneumono$again(Vector3d eye, IndirectBuffer lists, StaticQueue<RenderSection> parts, TerrainRenderType kind, CallbackInfo info) {
		if (!KeptDraws.on()) return;
		KeptDraws kept = pneumono$kept[kind.ordinal()];
		if (kept == null) kept = pneumono$kept[kind.ordinal()] = new KeptDraws();
		if (!kept.check(eye, pneumono$changes)) return;
		kept.draw(Renderer.getCommandBuffer(), lists);
		info.cancel();
	}

	/** VulkanMod copies as much as if every side of every part was in the list. So this waits until it is known how long the list got. */
	@WrapOperation(method = "buildDrawBatchesIndirect", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/memory/buffer/IndirectBuffer;recordCopyCmd(Ljava/nio/ByteBuffer;)V"))
	private void pneumono$later(IndirectBuffer lists, ByteBuffer list, Operation<Void> copy) {
		if (!KeptDraws.on()) copy.call(lists, list);
	}

	@WrapOperation(method = "buildDrawBatchesIndirect", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VK10;vkCmdDrawIndexedIndirect(Lorg/lwjgl/vulkan/VkCommandBuffer;JJII)V"))
	private void pneumono$keep(VkCommandBuffer frame, long buffer, long start, int count, int size, Operation<Void> draw, @Local(argsOnly = true) IndirectBuffer lists,
			@Local(argsOnly = true) TerrainRenderType kind) {
		KeptDraws kept = KeptDraws.on() ? pneumono$kept[kind.ordinal()] : null;
		if (kept == null) {
			draw.call(frame, buffer, start, count, size);
			return;
		}
		kept.keep(cmdBufferPtr, count);
		kept.draw(frame, lists);
	}

	@Inject(method = "buildDrawBatchesIndirect", at = @At("RETURN"))
	private void pneumono$written(Vector3d eye, IndirectBuffer lists, StaticQueue<RenderSection> parts, TerrainRenderType kind, CallbackInfo info) {
		KeptDraws kept = pneumono$kept[kind.ordinal()];
		if (kept != null) kept.end();
	}

	@WrapOperation(method = "<init>", at = @At(value = "NEW", target = "(ILnet/vulkanmod/vulkan/memory/MemoryType;)Lnet/vulkanmod/vulkan/memory/buffer/UniformBuffer;"))
	private UniformBuffer pneumono$together(int size, MemoryType memory, Operation<UniformBuffer> make) {
		return KeptDraws.on() ? new LandPlaces(size) : make.call(size, memory);
	}

	@WrapOperation(method = "bindBuffers", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/memory/buffer/BufferSlice;set(Lnet/vulkanmod/vulkan/memory/buffer/Buffer;JI)V"))
	private void pneumono$where(BufferSlice slice, Buffer places, long start, int size, Operation<Void> set) {
		set.call(slice, places, start + places.getOffset(), size);
	}

	/** VulkanMod never gave the places back. */
	@Inject(method = "free", at = @At("HEAD"))
	private void pneumono$free(CallbackInfo info) {
		if (!PneumonoClient.BASELINE) sectionDataBuffer.scheduleFree();
		for (KeptDraws kept : pneumono$kept) if (kept != null) kept.free();
	}
}
