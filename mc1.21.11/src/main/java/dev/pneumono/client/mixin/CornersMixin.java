package dev.pneumono.client.mixin;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.pneumono.client.platform.MobBoxes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Makes room for many corners at once. */
@Mixin(BufferBuilder.class)
abstract class CornersMixin implements MobBoxes.Room {
	@Shadow @Final private ByteBufferBuilder buffer;
	@Shadow @Final private VertexFormat format;
	@Shadow @Final private VertexFormat.Mode mode;
	@Shadow @Final private boolean fullFormat;
	@Shadow @Final private int vertexSize;
	@Shadow private int vertices;
	@Unique private MobBoxes.Unseen pneumono$unseen;
	/** How many of the corners you can't see through. */
	@Unique private int pneumono$solid;

	@Shadow
	private void ensureBuilding() {}

	@Shadow
	private void endLastVertex() {}

	@Override
	public int pneumono$corner() {
		return (fullFormat || format == DefaultVertexFormat.POSITION_TEX || format == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP) && mode == VertexFormat.Mode.QUADS && ((Object) this).getClass() == BufferBuilder.class ? vertexSize : 0;
	}

	@Override
	public long pneumono$room(int corners) {
		ensureBuilding();
		endLastVertex();
		if (vertices + corners > 16777215) throw new IllegalStateException("Trying to write too many vertices (>16777215) into BufferBuilder");
		vertices += corners;
		return buffer.reserve(vertexSize * corners);
	}

	@Override
	public void pneumono$solid(int corners) {
		pneumono$solid += corners;
	}

	@Override
	public boolean pneumono$seeThrough() {
		return pneumono$solid != vertices;
	}

	@Override
	public int pneumono$count() {
		return vertices;
	}

	@Override
	public long pneumono$last(int corners) {
		return buffer.reserve(0) - (long) vertexSize * corners;
	}

	@Override
	public MobBoxes.Unseen pneumono$unseen() {
		return pneumono$unseen;
	}

	@Override
	public void pneumono$unseen(MobBoxes.Unseen unseen) {
		pneumono$unseen = unseen;
	}
}
