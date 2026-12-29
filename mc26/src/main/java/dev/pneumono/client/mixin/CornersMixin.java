package dev.pneumono.client.mixin;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.pneumono.client.Corners;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Makes room for many corners at once. */
@Mixin(BufferBuilder.class)
abstract class CornersMixin implements Corners.Room {
	@Shadow @Final private ByteBufferBuilder buffer;
	@Shadow @Final private PrimitiveTopology primitiveTopology;
	@Shadow @Final private VertexFormat format;
	@Shadow @Final private boolean entityFormat;
	@Shadow @Final private int vertexSize;
	@Shadow private int vertices;

	@Shadow
	private void ensureBuilding() {}

	@Shadow
	private void endLastVertex() {}

	@Override
	public int pneumono$corner() {
		return (entityFormat || format == DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR || format == DefaultVertexFormat.POSITION_TEX_COLOR) && primitiveTopology == PrimitiveTopology.QUADS && ((Object) this).getClass() == BufferBuilder.class ? vertexSize : 0;
	}

	@Override
	public long pneumono$room(int corners) {
		ensureBuilding();
		endLastVertex();
		if (vertices + corners > 16777215) throw new IllegalStateException("Trying to write too many vertices (>16777215) into BufferBuilder");
		vertices += corners;
		return buffer.reserve(vertexSize * corners);
	}
}
