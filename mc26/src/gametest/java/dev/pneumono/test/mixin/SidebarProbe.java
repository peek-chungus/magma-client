package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Scoreboard.class)
abstract class SidebarProbe {
	@Inject(method = "listPlayerScores", at = @At("HEAD"))
	private void pneumono$count(CallbackInfoReturnable<?> info) {
		Work.sidebar++;
	}
}
