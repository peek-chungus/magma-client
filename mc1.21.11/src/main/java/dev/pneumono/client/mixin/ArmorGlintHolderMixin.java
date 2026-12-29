package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.ArmorGlint;
import net.minecraft.client.renderer.SubmitNodeStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(SubmitNodeStorage.ModelSubmit.class)
abstract class ArmorGlintHolderMixin implements ArmorGlint.Drawing {
	@Unique private ArmorGlint pneumono$glint;

	@Override
	public ArmorGlint pneumono$glint() {
		return pneumono$glint;
	}

	@Override
	public void pneumono$glint(ArmorGlint glint) {
		pneumono$glint = glint;
	}
}
