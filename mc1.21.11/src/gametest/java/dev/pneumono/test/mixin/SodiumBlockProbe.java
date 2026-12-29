package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same as {@link BlockProbe} for Sodium, which has its own way for blocks that are not part of the ground. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.frapi.render.SimpleBlockRenderContext", remap = false)
abstract class SodiumBlockProbe {
	@Inject(method = "bufferModel", at = @At("HEAD"))
	private void pneumono$count(CallbackInfo info) {
		Work.blocks++;
	}
}
