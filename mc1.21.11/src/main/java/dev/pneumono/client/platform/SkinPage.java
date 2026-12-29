package dev.pneumono.client.platform;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import dev.pneumono.client.Skins;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;

/** A big picture with room for many players and heads, see {@link Skins}. */
public final class SkinPage extends AbstractTexture {
	private static final int SIDE = 1024, ROW = SIDE / Skins.SIDE;
	public static final int PLACES = ROW * ROW;
	/** The game only asks this for the size of a picture. */
	private static final SpriteContents SIZE = new SpriteContents(Identifier.fromNamespaceAndPath("pneumono", "skin"), new FrameSize(Skins.SIDE, Skins.SIDE),
			new NativeImage(Skins.SIDE, Skins.SIDE, true));

	private final Identifier name;
	/** The same shader as the game uses for players. It only doesn't mix the colors with what is behind. */
	private final RenderType type;

	public SkinPage(int number) {
		name = Identifier.fromNamespaceAndPath("pneumono", "skins/" + number);
		texture = RenderSystem.getDevice().createTexture(name::toString, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, SIDE, SIDE, 1, 1);
		textureView = RenderSystem.getDevice().createTextureView(texture);
		sampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST);
		try (NativeImage empty = new NativeImage(SIDE, SIDE, true)) {
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, empty);
		}
		Minecraft.getInstance().getTextureManager().register(name, this);
		type = RenderTypes.entityCutoutNoCull(name);
	}

	public Place place(int i) {
		return new Place(this, i % ROW * Skins.SIDE, i / ROW * Skins.SIDE);
	}

	/** One player or head in it. */
	public static final class Place extends TextureAtlasSprite {
		private final SkinPage page;
		/** What {@link MobBoxes} knows about it, because it can't find that out from the big picture. */
		MobBoxes.Unseen unseen;

		private Place(SkinPage page, int x, int y) {
			super(page.name, SIZE, SIDE, SIDE, x, y, 0);
			this.page = page;
		}

		public RenderType type() {
			return page.type;
		}

		public void write(NativeImage image) {
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(page.texture, image, 0, 0, getX(), getY(), Skins.SIDE, Skins.SIDE, 0, 0);
			if (MobBoxes.ON) unseen = new MobBoxes.Unseen(false, new MobPicture(image).read());
		}
	}
}
