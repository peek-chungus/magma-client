package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.pneumono.client.Modules;
import dev.pneumono.client.vulkan.DrawLists;
import net.vulkanmod.render.chunk.buffer.DrawParametersBuffer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = DrawParametersBuffer.class, remap = false)
abstract class DrawParametersMixin {
	@WrapMethod(method = "allocateBuffer")
	private static long pneumono$take(Operation<Long> make) {
		return Modules.FEWER_FREEZES.on() ? DrawLists.take(make::call) : make.call();
	}

	@WrapMethod(method = "freeBuffer")
	private static void pneumono$keep(long list, Operation<Void> free) {
		if (Modules.FEWER_FREEZES.on()) DrawLists.keep(list);
		else free.call(list);
	}
}
