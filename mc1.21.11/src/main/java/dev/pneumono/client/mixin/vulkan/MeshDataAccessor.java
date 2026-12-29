package dev.pneumono.client.mixin.vulkan;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MeshData.class)
public interface MeshDataAccessor {
	@Accessor("vertexBuffer")
	ByteBufferBuilder.Result pneumono$corners();
}
