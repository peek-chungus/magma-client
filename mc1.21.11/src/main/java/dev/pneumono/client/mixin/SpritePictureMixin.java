package dev.pneumono.client.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import dev.pneumono.client.platform.MobPicture;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Looks at the picture of an item once, when the first of its faces is drawn. */
@Mixin(SpriteContents.class)
abstract class SpritePictureMixin implements MobPicture.Sprite {
	/** The picture and its smaller copies. */
	@Shadow NativeImage[] byMipLevel;
	@Unique private Boolean pneumono$solid;

	@Shadow
	public abstract boolean isAnimated();

	@Override
	public boolean pneumono$solid() {
		if (pneumono$solid == null) {
			boolean solid = !isAnimated();
			for (int i = 0; i < byMipLevel.length && solid; i++) solid = MobPicture.solid(byMipLevel[i]);
			pneumono$solid = solid;
		}
		return pneumono$solid;
	}
}
