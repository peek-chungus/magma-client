package dev.pneumono.client.platform;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.pneumono.client.Corners;
import dev.pneumono.client.LetterRun;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;

/** {@link LetterRun} as this version draws it. Letters on the screen have no light here. */
public final class TextRun extends LetterRun {
	public TextRun(TextRenderable[] letters) {
		super(letters);
	}

	@Override
	protected BufferBuilder buffer(ByteBufferBuilder page) {
		return new BufferBuilder(page, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
	}

	@Override
	protected void draw(TextRenderable letter, Matrix4f m, VertexConsumer out, int light, boolean flat) {
		letter.render(m, out, light, flat);
	}

	@Override
	protected boolean takes(int corner) {
		return corner == Corners.LETTER || corner == Corners.SCREEN_LETTER;
	}

	@Override
	protected void write(long to, int corner, Matrix4f m, int light) {
		boolean lit = corner == Corners.LETTER;
		for (int i = 0, at = 0; i < colors.length; i++, at += 3, to += corner) {
			float x = places[at], y = places[at + 1], z = places[at + 2];
			MemoryUtil.memPutLong(to, Corners.two(Corners.x(m, x, y, z), Corners.y(m, x, y, z)));
			MemoryUtil.memPutFloat(to + 8, Corners.z(m, x, y, z));
			MemoryUtil.memPutLong(to + 12, spots[i]);
			if (lit) MemoryUtil.memPutLong(to + 20, Corners.two(light, colors[i]));
			else MemoryUtil.memPutInt(to + 20, colors[i]);
		}
	}

	@Override
	public void render(Matrix4fc m, VertexConsumer out, int light, boolean flat) {
		write(m instanceof Matrix4f same ? same : new Matrix4f(m), out, light, flat);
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
	public GuiPipeline guiPipeline() {
		return letters[0].guiPipeline();
	}
}
