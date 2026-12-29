package dev.pneumono.client.mixin;

import dev.pneumono.client.Skins;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Remembers whose picture is used, so that nobody has to look for it in every frame. */
@Mixin(RenderType.class)
abstract class SkinTypeMixin implements Skins.Holder {
	@Shadow @Final private RenderSetup state;
	@Unique private Skins.Skin pneumono$skin;

	@Override
	public Skins.Skin pneumono$skin() {
		if (pneumono$skin == null) {
			Object picture = ((RenderSetupAccessor) (Object) state).pneumono$textures().get("Sampler0");
			pneumono$skin = Skins.of((RenderType) (Object) this, picture == null ? null : ((TextureBindingAccessor) picture).pneumono$location());
		}
		return pneumono$skin;
	}
}
