package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.PlayerTeam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The world's own server puts names together too, for the answers to commands. */
@Mixin(PlayerTeam.class)
abstract class NameProbe {
	@Inject(method = "formatNameForTeam", at = @At("HEAD"))
	private static void pneumono$count(CallbackInfoReturnable<?> info) {
		if (Minecraft.getInstance().isSameThread()) Work.names++;
	}
}
