package dev.pneumono.client.mixin;

import com.mojang.blaze3d.textures.GpuTexture;
import dev.pneumono.client.platform.MobPicture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GpuTexture.class)
abstract class PictureHolderMixin implements MobPicture.Holder {
	@Unique private MobPicture pneumono$picture;

	@Override
	public MobPicture pneumono$picture() {
		return pneumono$picture;
	}

	@Override
	public void pneumono$picture(MobPicture picture) {
		pneumono$picture = picture;
	}
}
