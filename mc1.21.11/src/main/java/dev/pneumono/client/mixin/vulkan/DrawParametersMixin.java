package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.pneumono.client.Modules;
import net.vulkanmod.render.chunk.buffer.DrawParametersBuffer;
import net.vulkanmod.render.vertex.TerrainRenderType;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** The lists of what to draw, one for each 128 blocks of the world in view. */
@Mixin(value = DrawParametersBuffer.class, remap = false)
abstract class DrawParametersMixin {
	@Unique private static long pneumono$empty;

	/**
	 * With each new world, VulkanMod filled 17 MB of them number by number, or 83 MB at view distance 32. Copying an empty one is
	 * faster, above all for the first world, when Java has not made that loop fast yet.
	 */
	@WrapMethod(method = "allocateBuffer")
	private static long pneumono$copyEmpty(Operation<Long> make) {
		if (!Modules.FEWER_FREEZES.on()) return make.call();
		if (pneumono$empty == 0) pneumono$empty = make.call();
		// Where the lists for one more kind of block would start
		long size = DrawParametersBuffer.getParamsPtr(0, 0, TerrainRenderType.VALUES.length, 0);
		long copy = MemoryUtil.nmemAlignedAlloc(32, size);
		MemoryUtil.memCopy(pneumono$empty, copy, size);
		return copy;
	}
}
