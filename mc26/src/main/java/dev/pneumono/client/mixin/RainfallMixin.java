package dev.pneumono.client.mixin;

import dev.pneumono.client.Rainfall;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Finds rain and snow with {@link Rainfall}. The game has already checked how much it rains. */
@Mixin(WeatherEffectRenderer.class)
abstract class RainfallMixin implements Rainfall.Sky {
	@Inject(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;floor(D)I", ordinal = 0), cancellable = true, require = 0)
	private void pneumono$find(ClientLevel level, float partial, Vec3 eyes, WeatherRenderState state, CallbackInfo info) {
		long ticks = level.getGameTime();
		if (Rainfall.find(this, level, eyes, state.radius, ticks, (ticks & 131071) + partial, partial, state.rainColumns, state.snowColumns)) info.cancel();
	}

	@Override
	public Biome.Precipitation pneumono$falls(Level level, BlockPos place) {
		return ((ClientLevel) level).getPrecipitationAt(place);
	}

	@Override
	public int pneumono$light(Level level, BlockPos place) {
		return LightCoordsUtil.getLightCoords(level, place);
	}
}
