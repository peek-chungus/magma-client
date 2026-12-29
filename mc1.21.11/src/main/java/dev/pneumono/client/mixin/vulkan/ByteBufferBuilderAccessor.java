package dev.pneumono.client.mixin.vulkan;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ByteBufferBuilder.class)
interface ByteBufferBuilderAccessor {
	/** 0 if it was given back. */
	@Accessor("pointer")
	long pneumono$address();

	/** Where the part begins that is being written. */
	@Accessor("nextResultOffset")
	long pneumono$start();
}
