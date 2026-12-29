package dev.pneumono.test.mixin;

import dev.pneumono.test.Work;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Scoreboard.class)
abstract class ScoreProbe {
	/** Finding out that something has no score is quick. */
	@Inject(method = "getPlayerScoreInfo", at = @At("RETURN"))
	private void pneumono$count(CallbackInfoReturnable<?> info) {
		if (info.getReturnValue() != null && Minecraft.getInstance().isSameThread()) Work.scores++;
	}
}
