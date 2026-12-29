package dev.pneumono.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.font.TextRenderable;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/** Letters of a text that are next to each other and on the same page of a font. They are drawn like one big letter. */
public abstract class LetterRun implements TextRenderable {
	private static final Matrix4f STILL = new Matrix4f();
	private static ByteBufferBuilder page;
	/** How many letters were drawn in one go so far. Only the test reads it. */
	public static int drawn;

	protected final TextRenderable[] letters;
	/** Where the corners are before the text is moved to its place: three numbers for each one. */
	protected float[] places;
	protected int[] colors;
	/** Their places on the page of the font. */
	protected long[] spots;
	/** Whether that is for the screen. In the world, a shadow lies a little behind its letter. */
	private boolean flat;

	protected LetterRun(TextRenderable[] letters) {
		this.letters = letters;
	}

	/** A buffer for corners that have a place, a color, a place on the page of the font, and a light, in this order. */
	protected abstract BufferBuilder buffer(ByteBufferBuilder page);

	protected abstract void draw(TextRenderable letter, Matrix4f m, VertexConsumer out, int light, boolean flat);

	/** Has the game write the letters without moving them, and remembers what it wrote. */
	private void learn(boolean flat) {
		this.flat = flat;
		if (page == null) page = new ByteBufferBuilder(1 << 16);
		BufferBuilder buffer = buffer(page);
		for (TextRenderable letter : letters) draw(letter, STILL, buffer, 0, flat);
		MeshData mesh = buffer.build();
		int count = mesh == null ? 0 : mesh.drawState().vertexCount();
		places = new float[count * 3];
		colors = new int[count];
		spots = new long[count];
		if (mesh == null) return;
		ByteBuffer bytes = mesh.vertexBuffer();
		int size = bytes.remaining() / count;
		long from = MemoryUtil.memAddress(bytes);
		for (int i = 0; i < count; i++, from += size) {
			for (int axis = 0; axis < 3; axis++) places[i * 3 + axis] = MemoryUtil.memGetFloat(from + axis * 4);
			colors[i] = MemoryUtil.memGetInt(from + 12);
			spots[i] = MemoryUtil.memGetLong(from + 16);
		}
		mesh.close();
	}

	/** Writes all letters in one go, with the same steps for each corner as the game. */
	protected final void write(Matrix4f m, VertexConsumer out, int light, boolean flat) {
		if (!(out instanceof Corners.Room room) || !takes(room.pneumono$corner())) {
			for (TextRenderable letter : letters) draw(letter, m, out, light, flat);
			return;
		}
		if (places == null || this.flat != flat) learn(flat);
		drawn += letters.length;
		if (colors.length > 0) write(room.pneumono$room(colors.length), room.pneumono$corner(), m, light);
	}

	/** Whether these are the corners of letters. */
	protected abstract boolean takes(int corner);

	protected abstract void write(long to, int corner, Matrix4f m, int light);

	@Override
	public float left() {
		float left = Float.MAX_VALUE;
		for (TextRenderable letter : letters) left = Math.min(left, letter.left());
		return left;
	}

	@Override
	public float top() {
		float top = Float.MAX_VALUE;
		for (TextRenderable letter : letters) top = Math.min(top, letter.top());
		return top;
	}

	@Override
	public float right() {
		float right = -Float.MAX_VALUE;
		for (TextRenderable letter : letters) right = Math.max(right, letter.right());
		return right;
	}

	@Override
	public float bottom() {
		float bottom = -Float.MAX_VALUE;
		for (TextRenderable letter : letters) bottom = Math.max(bottom, letter.bottom());
		return bottom;
	}
}
