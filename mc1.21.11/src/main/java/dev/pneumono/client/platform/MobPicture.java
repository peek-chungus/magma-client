package dev.pneumono.client.platform;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.pneumono.client.mixin.RenderTypeAccessor;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.lwjgl.system.MemoryUtil;

import java.util.BitSet;

/**
 * Where the picture on a mob is solid and where it shows nothing. Many mobs have holes in their picture, and through a hole you see
 * the other side of the box from within, so {@link MobBoxes} has to know. Render thread only.
 */
public final class MobPicture {
	/** A texture on the graphics card that remembers its picture. */
	public interface Holder {
		MobPicture pneumono$picture();

		void pneumono$picture(MobPicture picture);
	}

	/** A picture that is part of a big one with many others, like those of items. */
	public interface Sprite {
		/** See {@link MobPicture#solid(NativeImage)}. */
		boolean pneumono$solid();
	}

	private static final int LARGEST = 1024;
	/** The game's shader throws away everything below a tenth. */
	private static final int SHOWS = 26;

	/** The pixels, until they are needed for the first time. */
	private NativeImage image;
	private int width, height;
	private final BitSet solid = new BitSet(), shows = new BitSet();
	private boolean seeThrough = true;
	private final Reference2IntOpenHashMap<MobBoxes.Shape> known = new Reference2IntOpenHashMap<>();

	/** For a picture that stays in memory, like a player's skin. It only counts if it is used for a mob, so this waits for that. */
	public MobPicture(NativeImage image) {
		this.image = image;
		known.defaultReturnValue(-1);
	}

	/** Looks at the pixels. The game forgets most pictures as soon as the graphics card has them. */
	public MobPicture read() {
		NativeImage image = this.image;
		this.image = null;
		// An image that was closed has no pixels.
		if (image.getPointer() == 0 || image.format() != NativeImage.Format.RGBA || image.getWidth() > LARGEST || image.getHeight() > LARGEST) return this;
		width = image.getWidth();
		height = image.getHeight();
		for (int i = 0, size = width * height; i < size; i++) {
			int alpha = MemoryUtil.memGetInt(image.getPointer() + i * 4L) >>> 24;
			if (alpha >= SHOWS) shows.set(i);
			if (alpha == 255) solid.set(i);
		}
		seeThrough = !solid.equals(shows);
		return this;
	}

	/** Whether every pixel is either there or not. Things with such a picture look the same, no matter which of them is drawn first. */
	public static boolean solid(NativeImage image) {
		return image.getPointer() != 0 && image.format() == NativeImage.Format.RGBA && !new MobPicture(image).seeThrough();
	}

	/** Whether you can see through some pixels, but not completely. */
	boolean seeThrough() {
		if (image != null) read();
		return seeThrough;
	}

	/** The picture that things of this type are drawn with, or null if nobody knows it. */
	static MobPicture of(RenderType type) {
		RenderSetup.TextureAndSampler texture = ((RenderTypeAccessor) type).pneumono$state().getTextures().get("Sampler0");
		// A smooth picture mixes each pixel with the ones next to it, and one with smaller copies shows those from far away.
		if (texture == null || texture.sampler().getMagFilter() != FilterMode.NEAREST || texture.sampler().getMinFilter() != FilterMode.NEAREST) return null;
		GpuTexture card = texture.textureView().texture();
		return card.getMipLevels() == 1 ? ((Holder) card).pneumono$picture() : null;
	}

	/** For each side of the box, whether it is solid (lower six bits) and whether it shows nothing (upper six bits). */
	int sides(MobBoxes.Shape shape) {
		int sides = known.getInt(shape);
		if (sides >= 0) return sides;
		if (image != null) read();
		sides = 0;
		for (int i = 0; i < shape.side.length; i++) {
			float left = 1, right = 0, top = 1, bottom = 0;
			for (int j = i * 4; j < i * 4 + 4; j++) {
				float u = MobBoxes.first(shape.spot[j]), v = MobBoxes.second(shape.spot[j]);
				left = Math.min(left, u);
				right = Math.max(right, u);
				top = Math.min(top, v);
				bottom = Math.max(bottom, v);
			}
			if (left < 0 || top < 0 || right > 1 || bottom > 1) continue; // It would start again from the other end.
			sides |= look(left, right, top, bottom) << shape.side[i];
		}
		known.put(shape, sides);
		return sides;
	}

	/** Bit 0 if this part is solid, bit 6 if it shows nothing. A part without a size is neither. */
	private int look(float left, float right, float top, float bottom) {
		// A little is taken off, because a side can end a hair behind the last pixel.
		int x0 = (int) (left * width + 0.001f), x1 = (int) Math.ceil(right * width - 0.001f), y0 = (int) (top * height + 0.001f), y1 = (int) Math.ceil(bottom * height - 0.001f);
		if (x0 >= x1 || y0 >= y1) return 0;
		boolean isSolid = true, showsNothing = true;
		for (int y = y0; y < y1 && (isSolid || showsNothing); y++) {
			isSolid &= solid.nextClearBit(y * width + x0) >= y * width + x1;
			int next = shows.nextSetBit(y * width + x0);
			showsNothing &= next < 0 || next >= y * width + x1;
		}
		return (isSolid ? 1 : 0) | (showsNothing ? 1 << 6 : 0);
	}
}
