package dev.pneumono.test;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.Corners;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Keeps what the graphics card would get, for each way of drawing. */
public final class Caught implements AutoCloseable {
	private final Map<RenderType, BufferBuilder> builders = new LinkedHashMap<>();
	private final List<ByteBufferBuilder> memory = new ArrayList<>();

	public VertexConsumer get(RenderType type) {
		return builders.computeIfAbsent(type, t -> {
			ByteBufferBuilder room = new ByteBufferBuilder(1 << 14);
			memory.add(room);
			return Parts.builder(room, t);
		});
	}

	Map<RenderType, byte[]> bytes() {
		Map<RenderType, byte[]> all = new LinkedHashMap<>();
		builders.forEach((type, builder) -> {
			try (MeshData mesh = builder.build()) {
				if (mesh == null) return;
				byte[] bytes = new byte[mesh.vertexBuffer().remaining()];
				mesh.vertexBuffer().get(bytes);
				// The last byte of a corner means nothing. The game leaves in it what was there before.
				if (type.format().getVertexSize() == Corners.WHOLE) for (int i = Corners.WHOLE - 1; i < bytes.length; i += Corners.WHOLE) bytes[i] = 0;
				all.put(type, bytes);
			}
		});
		return all;
	}

	@Override
	public void close() {
		memory.forEach(ByteBufferBuilder::close);
	}
}
