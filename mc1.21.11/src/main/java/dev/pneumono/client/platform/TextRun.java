package dev.pneumono.client.platform;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.pneumono.client.Corners;
import dev.pneumono.client.LetterRun;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/** {@link LetterRun} as this version draws it. */
public final class TextRun extends LetterRun {
	public TextRun(TextRenderable[] letters) {
		super(letters);
	}

	@Override
	protected BufferBuilder buffer(ByteBufferBuilder page) {
		return new BufferBuilder(page, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
	}

	@Override
	protected void draw(TextRenderable letter, Matrix4f m, VertexConsumer out, int light, boolean flat) {
		letter.render(m, out, light, flat);
	}

	@Override
	protected boolean takes(int corner) {
		return corner == Corners.LETTER;
	}

	@Override
	protected void write(long to, int corner, Matrix4f m, int light) {
		for (int i = 0, at = 0; i < colors.length; i++, at += 3, to += Corners.LETTER) {
			float x = places[at], y = places[at + 1], z = places[at + 2];
			MemoryUtil.memPutLong(to, Corners.two(Corners.x(m, x, y, z), Corners.y(m, x, y, z)));
			MemoryUtil.memPutLong(to + 8, Corners.two(Float.floatToRawIntBits(Corners.z(m, x, y, z)), colors[i]));
			MemoryUtil.memPutLong(to + 16, spots[i]);
			MemoryUtil.memPutInt(to + 24, light);
		}
	}

	@Override
	public void render(Matrix4f m, VertexConsumer out, int light, boolean flat) {
		write(m, out, light, flat);
	}

	@Override
	public RenderType renderType(Font.DisplayMode mode) {
		return letters[0].renderType(mode);
	}

	@Override
	public GpuTextureView textureView() {
		return letters[0].textureView();
	}

	@Override
	public RenderPipeline guiPipeline() {
		return letters[0].guiPipeline();
	}
}
