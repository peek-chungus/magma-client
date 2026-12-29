package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import dev.pneumono.client.CardCorners;
import dev.pneumono.client.platform.MobBoxes;
import dev.pneumono.client.vulkan.CornerKernel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps faces for the graphics card in place of their corners, as long as there is nothing else in here. */
@Mixin(BufferBuilder.class)
abstract class BufferBuilderMixin implements MobBoxes.Room, CardCorners.Holder {
	@Shadow @Final private ByteBufferBuilder buffer;
	@Shadow @Final private int vertexSize;
	@Shadow private int vertices;
	@Unique private CardCorners.Mesh pneumono$mesh;

	@Override
	public CardCorners.Mesh pneumono$mesh(int faces) {
		if (!CardCorners.on || vertices != (pneumono$mesh == null ? 0 : pneumono$mesh.faces() * 4) || !CardCorners.room(faces)) return null;
		if (pneumono$mesh == null) pneumono$mesh = CardCorners.mesh(this, vertexSize);
		return pneumono$mesh;
	}

	@Override
	public CardCorners.Mesh pneumono$onCard() {
		return pneumono$mesh;
	}

	@ModifyReturnValue(method = "build", at = @At("RETURN"))
	private MeshData pneumono$handOver(MeshData mesh) {
		if (pneumono$mesh == null) return mesh;
		if (mesh == null) pneumono$mesh.holder(null);
		else ((CornerKernel.Result) ((MeshDataAccessor) mesh).pneumono$corners()).pneumono$onCard(pneumono$mesh);
		pneumono$mesh = null;
		return mesh;
	}

	@Override
	public void pneumono$write() {
		ByteBufferBuilderAccessor memory = (ByteBufferBuilderAccessor) buffer;
		if (memory.pneumono$address() != 0) pneumono$mesh.write(memory.pneumono$address() + memory.pneumono$start());
		pneumono$mesh = null;
	}
}
