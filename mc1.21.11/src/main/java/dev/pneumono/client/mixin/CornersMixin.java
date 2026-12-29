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

	@Shadow
	private void ensureBuilding() {}

	@Shadow
	private void endLastVertex() {}

	@Override
	public int pneumono$corner() {
		return (fullFormat || format == DefaultVertexFormat.POSITION_TEX) && mode == VertexFormat.Mode.QUADS && ((Object) this).getClass() == BufferBuilder.class ? vertexSize : 0;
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
	public MobBoxes.Unseen pneumono$unseen() {
		return pneumono$unseen;
	}

	@Override
	public void pneumono$unseen(MobBoxes.Unseen unseen) {
		pneumono$unseen = unseen;
	}
}
