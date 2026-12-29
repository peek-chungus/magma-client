package langtest.mixin;

import langtest.Route;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.ParticlesRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves out everything but the land, for the pictures and for a fairer comparison with programs that only draw land. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Shadow @Final private ParticlesRenderState particlesRenderState;

	@Inject(method = {"addSkyPass", "addCloudsPass", "addWeatherPass", "submitEntities"}, at = @At("HEAD"), cancellable = true)
	private void langtest$skip(CallbackInfo info) {
		if (Route.onlyLand) info.cancel();
	}

	@Inject(method = "addParticlesPass", at = @At("HEAD"), cancellable = true)
	private void langtest$noParticles(CallbackInfo info) {
		if (!Route.onlyLand) return;
		particlesRenderState.reset();
		info.cancel();
	}
}
